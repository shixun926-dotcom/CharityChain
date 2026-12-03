package com.charitychain.common.api;

import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.Optional;

/**
 * 全局错误码，与设计文档 7.3「完整错误码表」逐条对应。
 *
 * <p>格式：{@code ERR-} + 3 位模块码 + 2 位序号。模块段位：
 * <ul>
 *   <li>1xxxx 通用/参数</li>
 *   <li>2xxxx 认证与权限</li>
 *   <li>3xxxx 项目</li>
 *   <li>4xxxx 捐赠/支出</li>
 *   <li>5xxxx 文件</li>
 *   <li>6xxxx 区块链</li>
 *   <li>7xxxx 系统</li>
 * </ul>
 *
 * <p><b>HTTP 状态码与业务码必须同时正确</b>（文档 7.3 末尾的提醒）：
 * 全部返回 200 再把错误塞进 body，会让前端拦截器、网关和监控都失去判断依据。</p>
 */
public enum ErrorCode {

    // ---------- 成功 ----------
    SUCCESS("0", HttpStatus.OK, "ok"),

    // ---------- 1xxxx 通用/参数 ----------
    INVALID_REQUEST("ERR-10001", HttpStatus.BAD_REQUEST, "请求参数格式错误"),
    PARAM_INVALID("ERR-10002", HttpStatus.BAD_REQUEST, "参数校验未通过"),
    RESOURCE_NOT_FOUND("ERR-10003", HttpStatus.NOT_FOUND, "资源不存在"),
    METHOD_NOT_ALLOWED("ERR-10004", HttpStatus.METHOD_NOT_ALLOWED, "请求方法不支持"),
    TOO_MANY_REQUESTS("ERR-10005", HttpStatus.TOO_MANY_REQUESTS, "操作过于频繁，请稍后再试"),
    SYSTEM_BUSY("ERR-10006", HttpStatus.INTERNAL_SERVER_ERROR, "系统繁忙，请稍后重试"),

    // ---------- 2xxxx 认证与权限 ----------
    LOGIN_FAILED("ERR-20001", HttpStatus.UNAUTHORIZED, "用户名或密码错误"),
    TOKEN_EXPIRED("ERR-20002", HttpStatus.UNAUTHORIZED, "登录已过期，请重新登录"),
    UNAUTHORIZED("ERR-20003", HttpStatus.UNAUTHORIZED, "未登录"),
    ACCOUNT_DISABLED("ERR-20004", HttpStatus.FORBIDDEN, "账号已被禁用"),
    ACCOUNT_LOCKED("ERR-20005", HttpStatus.LOCKED, "账号已锁定，请 15 分钟后重试"),
    USERNAME_EXISTS("ERR-20006", HttpStatus.CONFLICT, "用户名已存在"),
    USER_NOT_FOUND("ERR-20007", HttpStatus.NOT_FOUND, "用户不存在"),
    SELF_OPERATION_DENIED("ERR-20008", HttpStatus.FORBIDDEN, "不允许对自身执行此操作"),
    LAST_ADMIN_DENIED("ERR-20009", HttpStatus.CONFLICT, "不能禁用或降级最后一名系统管理员"),
    ROLE_INVALID("ERR-20010", HttpStatus.BAD_REQUEST, "角色不合法"),
    ACCESS_DENIED("ERR-20100", HttpStatus.FORBIDDEN, "权限不足"),

    // ---------- 3xxxx 项目 ----------
    PROJECT_NOT_FOUND("ERR-30001", HttpStatus.BAD_REQUEST, "项目不存在"),
    REQUIRED_FIELD_MISSING("ERR-30002", HttpStatus.BAD_REQUEST, "必填项缺失"),
    PROJECT_STATUS_CONFLICT("ERR-30003", HttpStatus.CONFLICT, "当前状态不允许此操作"),
    PROJECT_TARGET_INVALID("ERR-30004", HttpStatus.BAD_REQUEST, "目标金额不合法（1 元 ~ 100 万元）"),
    PROJECT_TIME_INVALID("ERR-30005", HttpStatus.BAD_REQUEST, "项目起止时间不合法"),
    PROJECT_IMMUTABLE_AFTER_PUBLISH("ERR-30006", HttpStatus.CONFLICT, "已发布项目不可修改目标金额与时间"),
    PROJECT_PENDING_LIMIT("ERR-30007", HttpStatus.CONFLICT, "待审核项目数量已达上限"),
    PROJECT_DELETE_NOT_DRAFT("ERR-30008", HttpStatus.CONFLICT, "仅草稿项目可删除"),
    PROJECT_REJECT_REMARK_REQUIRED("ERR-30009", HttpStatus.BAD_REQUEST, "驳回时必须填写审核意见"),
    PROJECT_FORBIDDEN("ERR-30301", HttpStatus.FORBIDDEN, "无权操作该项目"),

    // ---------- 4xxxx 捐赠/支出 ----------
    DONATION_AMOUNT_INVALID("ERR-40001", HttpStatus.BAD_REQUEST, "捐赠金额不合法"),
    PROJECT_CLOSED("ERR-40002", HttpStatus.CONFLICT, "项目已结束，无法捐赠"),
    PROJECT_NOT_OPEN("ERR-40003", HttpStatus.CONFLICT, "项目尚未开放捐赠"),
    DONATION_USER_LIMIT("ERR-40004", HttpStatus.CONFLICT, "已达单用户捐赠上限"),
    IDEMPOTENCY_KEY_MISSING("ERR-40005", HttpStatus.BAD_REQUEST, "幂等键缺失"),
    EXPENSE_AMOUNT_INVALID("ERR-40101", HttpStatus.BAD_REQUEST, "支出金额不合法"),
    BALANCE_NOT_ENOUGH("ERR-40102", HttpStatus.CONFLICT, "可用余额不足"),
    PROOF_REQUIRED("ERR-40103", HttpStatus.BAD_REQUEST, "必须上传证明材料"),
    EXPENSE_ALREADY_REVERSED("ERR-40104", HttpStatus.CONFLICT, "该支出已被冲销"),
    REVERSAL_NOT_ALLOWED("ERR-40105", HttpStatus.CONFLICT, "冲销记录不可再被冲销"),
    EXPENSE_FORBIDDEN("ERR-40301", HttpStatus.FORBIDDEN, "无权操作该支出"),

    // ---------- 5xxxx 文件 ----------
    FILE_TYPE_NOT_SUPPORTED("ERR-50001", HttpStatus.BAD_REQUEST, "文件类型不支持"),
    FILE_TOO_LARGE("ERR-50002", HttpStatus.PAYLOAD_TOO_LARGE, "文件超过 5MB"),
    FILE_CONTENT_MISMATCH("ERR-50003", HttpStatus.BAD_REQUEST, "文件内容与类型不符"),
    FILE_FORBIDDEN("ERR-50004", HttpStatus.FORBIDDEN, "无权访问该文件"),

    // ---------- 6xxxx 区块链 ----------
    CHAIN_TX_FAILED("ERR-60001", HttpStatus.INTERNAL_SERVER_ERROR, "链上交易执行失败"),
    CHAIN_NODE_UNAVAILABLE("ERR-60002", HttpStatus.SERVICE_UNAVAILABLE, "区块链节点不可用"),
    CHAIN_QUEUE_BUSY("ERR-60003", HttpStatus.SERVICE_UNAVAILABLE, "上链服务繁忙，请稍后查看"),
    CHAIN_RECORD_NOT_FOUND("ERR-60004", HttpStatus.NOT_FOUND, "链上不存在该记录"),
    CHAIN_RECORD_PENDING("ERR-60005", HttpStatus.BAD_REQUEST, "记录未完成上链，暂不可验证"),

    // ---------- 7xxxx 系统 ----------
    DB_ERROR("ERR-70001", HttpStatus.INTERNAL_SERVER_ERROR, "数据库操作失败"),
    TASK_QUEUE_ERROR("ERR-70002", HttpStatus.SERVICE_UNAVAILABLE, "任务队列异常");

    private final String code;
    private final HttpStatus httpStatus;
    private final String message;

    ErrorCode(String code, HttpStatus httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }

    /** 按错误码字符串查找，用于日志分析或测试断言；未匹配返回空。 */
    public static Optional<ErrorCode> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(item -> item.code.equals(code))
                .findFirst();
    }
}
