# 后端 · 公共层

Spring Boot 3.5（Java 17 字节码），当前只包含**公共层**：统一响应、错误码、异常处理、
参数校验、摘要服务、金额与单号工具。**尚未引入持久层与 Web3j**，因此启动不依赖 MySQL 与链节点。

```bash
mvn test              # 58 项测试
mvn spring-boot:run   # http://localhost:8080
```

---

## 一、目录与职责

```text
common/
├── api/         ApiResponse、PageResult、ErrorCode、ValidationErrorData
├── constant/    CommonConstants（时区/请求头/分页）、RecordType（摘要类型）
├── exception/   BizException、FieldErrorItem、GlobalExceptionHandler
├── util/        DigestService、MoneyUtils、BizNoGenerator(+Type/SequenceProvider)
├── config/      JacksonConfig（时间格式）、TimeConfig（Clock）
└── web/         RequestContext、RequestIdFilter
```

依赖方向是单向的：`controller → service → util`，`api/exception` 被所有层依赖，
**`util` 不反向依赖 `web` 之外的业务模块**。

---

## 二、写一个接口的标准姿势

```java
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    @GetMapping("/{projectNo}")
    public ApiResponse<ProjectVO> detail(@PathVariable String projectNo) {
        return ApiResponse.ok(projectService.detail(projectNo));
    }
}
```

四条约定：

| 约定 | 说明 |
|---|---|
| 返回值用 `ApiResponse<T>` | 不要返回 `ResponseEntity` 拼 body；HTTP 状态由 `GlobalExceptionHandler` 统一决定 |
| 分页用 `PageResult<T>` | `page` 从 1 开始，`size` 上限 100 |
| 校验用注解 | `@Valid @RequestBody`、`@RequestParam @Min(1)`；中文文案已在 `ValidationMessages.properties` |
| 业务失败抛 `BizException` | 不要 `return ApiResponse.of(...)`，否则 HTTP 状态会变成 200 |

失败示例：

```java
// 用错误码默认文案
throw new BizException(ErrorCode.BALANCE_NOT_ENOUGH);

// 需要补充上下文时覆盖文案
throw new BizException(ErrorCode.BALANCE_NOT_ENOUGH, "可用余额不足，当前 ¥18,000.00");

// 参数类失败，带字段明细（前端据此高亮表单）
throw BizException.param("amountCent", "单笔捐赠不得超过 ¥10,000");
```

响应形状（文档 7.2）：

```json
{ "code": "0", "message": "ok", "data": {}, "requestId": "9f3a7c21-...", "timestamp": "2026-12-02T12:31:12+08:00" }
```

> `data` 即使为 `null` 也会输出（`@JsonInclude(ALWAYS)`），前端不必判断字段是否存在。
> `code` 固定是**字符串** `"0"`，不要改成数字。

---

## 三、摘要服务（最容易出事的一块）

摘要必须三方一致：链下计算、链上存储、验证重算。口径见文档 5.5，实现唯一入口是
`DigestService`，**任何模块都不得自行拼接字符串**。

```java
String digest = digestService.digestDonation(donationNo, projectNo, amountCent, donatedAtEpoch, donorRef);
String onChain = digestService.toOnChainDigest(digest);   // "0x" + 64 hex
boolean ok = digestService.matches(storedDigest, chainDigest); // 忽略 0x 与大小写
```

四个便捷方法：

| 方法 | `extra` 内容 |
|---|---|
| `digestProject(projectNo, targetAmountCent, startAtEpoch)` | 目标金额 |
| `digestDonation(donationNo, projectNo, amountCent, donatedAtEpoch, donorRef)` | 小写派生地址 |
| `digestExpense(expenseNo, projectNo, amountCent, occurredAtEpoch, categoryCode, proofSha256Hex)` | `分类码:SHA256`（无证明用 64 个 0） |
| `digestReversal(reversalNo, projectNo, amountCent, occurredAtEpoch, originalExpenseNo)` | 被冲销支出单号 |

实现细节：

- **入参规范化**：单号去空格转大写；派生地址转小写；分类码转大写；证明摘要转小写。
- **严格校验**：金额 ≤ 0、时间戳 ≤ 0、零地址、非 64 位 hex、`extra` 含 `|` 一律拒绝，
  抛 `ERR-10002` 并指向具体字段——摘要算错属于数据完整性事故，不能静默容忍。
- **时间一律用秒级 epoch**（`long`），不要传 `LocalDateTime`：毫秒与时区解释差异会导致
  「数据没改但验证失败」。
- `canonicalString(...)` 返回参与哈希的原串，用于验证页的差异对比展示。

固定向量测试在 `DigestServiceTest`：文档 5.5.5 的 4 条 + 数据库种子的 3 条。
改拼装逻辑必然红灯，这是刻意的。

---

## 四、金额与单号

```java
MoneyUtils.formatYuan(500_000L);        // "¥5,000.00"
MoneyUtils.yuanToCent(new BigDecimal("50.00")); // 5000，三位小数会抛错而不是四舍五入

String no = bizNoGenerator.next(BizNoType.DONATION); // DNT20261202000001
```

| 类型 | 格式 |
|---|---|
| `PROJECT` / `DONATION` / `EXPENSE` / `REVERSAL` | 前缀 + `yyyyMMdd` + 6 位序号 |
| `CHAIN_TASK` | `TASK` + `yyyyMMddHHmmss` + 6 位序号 |

> ⚠️ 当前默认的 `InMemoryBizNoSequenceProvider` 是**进程内计数**，重启后从 1 重新开始。
> 单实例演示可用；接持久层时必须换成 DB/Redis 实现（实现 `BizNoSequenceProvider`，
> 并把 `app.biz.biz-no-provider` 改为对应值）。

---

## 五、追踪号

`RequestIdFilter` 读取 `X-Request-Id`（非法则重新生成 UUID），写入 ThreadLocal 与 MDC，
回写响应头，请求结束清理。日志 pattern 已带 `%X{requestId}`：

```text
2026-12-02 13:56:17 WARN  [aff0a4bf-aa12-4427-a800-f8400b45b5e4] c.c.c.e.GlobalExceptionHandler - 资源不存在 path=/api/ping
```

用户报障时报这串，就能在日志里定位到那一次请求。

---

## 六、异常处理矩阵

| 异常 | HTTP | code |
|---|---|---|
| `BizException` | 由 `ErrorCode` 决定 | 对应错误码 |
| `MethodArgumentNotValidException` / `BindException` / `ConstraintViolationException` | 400 | `ERR-10002` + `data.fieldErrors` |
| `HttpMessageNotReadableException` | 400 | `ERR-10001` |
| `NoResourceFoundException` | 404 | `ERR-10003` |
| `HttpRequestMethodNotSupportedException` | 405 | `ERR-10004` |
| `MaxUploadSizeExceededException` | 413 | `ERR-50002` |
| 其他 `Exception` | 500 | `ERR-10006`（**不返回堆栈**） |

新增错误码时，必须同步文档 7.3 的错误码表与前端 `constants.js`，否则前端只能显示兜底文案。

---

## 七、测试

```bash
mvn test
```

| 测试类 | 覆盖 |
|---|---|
| `DigestServiceTest` | 7 条固定向量、规范化、敏感性、全部非法入参 |
| `GlobalExceptionHandlerTest` | 真实 MVC 管道：200/400/404/405/409/500、`requestId` 回写、堆栈不外泄 |
| `ApiResponseTest` / `PageResultTest` | 响应形状、页数计算、边界拒绝 |
| `MoneyUtilsTest` / `BizNoGeneratorTest` | 金额精度、单号格式与时区、序号用尽 |

`@WebMvcTest` 不启动数据库与链，跑一遍约 5 秒，适合每次改动后执行。
