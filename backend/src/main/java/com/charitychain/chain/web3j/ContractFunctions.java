package com.charitychain.chain.web3j;

import com.charitychain.chain.entity.ChainTask;
import com.charitychain.common.constant.RecordType;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Bool;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.abi.datatypes.generated.Uint64;
import org.web3j.abi.datatypes.generated.Uint8;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 合约 ABI 编码/解码的纯函数集合（文档 5.3.1 / 8.4）。
 *
 * <p>刻意不生成 Web3j 包装类：生成类随 ABI 变化需要重新跑代码生成，而本项目只调用
 * 合约的 4 个写入方法与 4 个读取方法。这里用 Web3j 原生 {@link Function} 显式声明
 * 参数与返回值，ABI 与合约保持单一来源（{@code CharityChain.abi} 用于人工核对），
 * 且这些方法<b>不依赖网络</b>，可独立单测。</p>
 *
 * <p>字段命名刻意沿用上链 payload（如 {@code donatedAtEpoch} / {@code startAtEpoch}），
 * 使读链账本返回的字段与 Mock 阶段完全一致，验证服务不用区分数据来源。</p>
 */
public final class ContractFunctions {

    private ContractFunctions() {
    }

    /** 合约 recordType：0=项目 1=捐赠 2=支出/冲销。 */
    public static int recordTypeCode(RecordType type) {
        return switch (type) {
            case PROJECT -> 0;
            case DONATION -> 1;
            case EXPENSE, REVERSAL -> 2;
        };
    }

    /** 由上链任务的 method + payload 组装合约写入函数。 */
    public static Function writeFunction(ChainTask task, Map<String, Object> payload) {
        String method = str(payload.get("method"));
        if (method == null) {
            throw new IllegalArgumentException("上链 payload 缺少 method");
        }
        return switch (method) {
            case "createProject" -> createProject(task, payload);
            case "donate" -> donate(payload);
            case "recordExpense" -> recordExpense(payload);
            case "reverseExpense" -> reverseExpense(payload);
            default -> throw new IllegalArgumentException("未知合约写入方法: " + method);
        };
    }

    private static Function createProject(ChainTask task, Map<String, Object> payload) {
        return new Function("createProject", List.of(
                bytes32(task.getRecordKey(), "recordKey"),
                new Utf8String(requiredStr(payload.get("bizNo"), "bizNo")),
                new Uint256(BigInteger.valueOf(num(payload.get("targetAmount"), "targetAmount"))),
                new Uint64(num(payload.get("startAtEpoch"), "startAtEpoch")),
                bytes32(payload.get("digest"), "digest")
        ), List.of());
    }

    private static Function donate(Map<String, Object> payload) {
        return new Function("donate", List.of(
                bytes32(payload.get("projectKey"), "projectKey"),
                bytes32(payload.get("donationKey"), "donationKey"),
                new Address(requiredStr(payload.get("donor"), "donor")),
                new Uint256(BigInteger.valueOf(num(payload.get("amount"), "amount"))),
                new Uint64(num(payload.get("donatedAtEpoch"), "donatedAtEpoch")),
                bytes32(payload.get("digest"), "digest")
        ), List.of());
    }

    private static Function recordExpense(Map<String, Object> payload) {
        // 阶段二 payload 尚无 proofDigest（文档 14.2 缺口 P1 文件上传）；
        // 合约允许 bytes32(0)，不阻断上链。proofDigest 一旦出现在 payload 就优先使用。
        Object proof = payload.get("proofDigest");
        if (proof == null) {
            proof = payload.get("proofSha256");
        }
        return new Function("recordExpense", List.of(
                bytes32(payload.get("projectKey"), "projectKey"),
                bytes32(payload.get("expenseKey"), "expenseKey"),
                new Uint256(BigInteger.valueOf(num(payload.get("amount"), "amount"))),
                new Uint64(num(payload.get("occurredAtEpoch"), "occurredAtEpoch")),
                proof == null ? Bytes32.DEFAULT : bytes32(proof, "proofDigest"),
                bytes32(payload.get("digest"), "digest")
        ), List.of());
    }

    private static Function reverseExpense(Map<String, Object> payload) {
        return new Function("reverseExpense", List.of(
                bytes32(payload.get("projectKey"), "projectKey"),
                bytes32(payload.get("reversalKey"), "reversalKey"),
                bytes32(payload.get("originalKey"), "originalKey"),
                new Uint64(num(payload.get("occurredAtEpoch"), "occurredAtEpoch")),
                bytes32(payload.get("digest"), "digest")
        ), List.of());
    }

    /** 读存证函数：项目 getProjectInfo / 捐赠 getDonation / 支出与冲销 getExpense。 */
    public static Function readFunction(RecordType type, String keyHex) {
        Bytes32 key = bytes32(keyHex, "recordKey");
        return switch (type) {
            case PROJECT -> new Function("getProjectInfo", List.of(key),
                    List.of(TypeReference.create(Utf8String.class), TypeReference.create(Uint256.class),
                            TypeReference.create(Uint256.class), TypeReference.create(Uint256.class),
                            TypeReference.create(Uint64.class), TypeReference.create(Bytes32.class)));
            case DONATION -> new Function("getDonation", List.of(key),
                    List.of(TypeReference.create(Bytes32.class), TypeReference.create(Uint256.class),
                            TypeReference.create(Address.class), TypeReference.create(Uint64.class),
                            TypeReference.create(Bytes32.class)));
            case EXPENSE, REVERSAL -> new Function("getExpense", List.of(key),
                    List.of(TypeReference.create(Bytes32.class), TypeReference.create(Uint256.class),
                            TypeReference.create(Uint64.class), TypeReference.create(Bytes32.class),
                            TypeReference.create(Bytes32.class), TypeReference.create(Bytes32.class),
                            TypeReference.create(Bool.class)));
        };
    }

    /** 幂等预检函数：recordExists(uint8,bytes32)。 */
    public static Function recordExistsFunction(RecordType type, String keyHex) {
        return new Function("recordExists",
                List.of(new Uint8(BigInteger.valueOf(recordTypeCode(type))), bytes32(keyHex, "recordKey")),
                List.of(TypeReference.create(Bool.class)));
    }

    /** 解码 recordExists 的布尔返回值（ABI bool 为 32 字节 0/1）。 */
    public static boolean decodeExists(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return false;
        }
        String clean = Numeric.cleanHexPrefix(encoded);
        if (clean.length() < 64 || !clean.matches("[0-9a-fA-F]{64,}")) {
            throw new IllegalArgumentException("recordExists 返回值不是 ABI bool: " + encoded);
        }
        return Numeric.toBigIntNoPrefix(clean).signum() != 0;
    }

    /**
     * 解码读链结果，字段名与 payload / {@code DbChainLedger} 完全一致。
     * 合约没有保存支出 category（只有 proofDigest），因此该字段为 null，
     * 验证时以 digest 为准，字段差异展示为空属预期行为。
     */
    public static Map<String, Object> decodeRead(RecordType type, String encoded) {
        List<Type> v = FunctionReturnDecoder.decode(encoded, readFunction(type,
                "0x" + "00".repeat(32)).getOutputParameters());
        if (v.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        switch (type) {
            case PROJECT -> {
                fields.put("bizNo", v.get(0).getValue());
                fields.put("targetAmount", ((Uint256) v.get(1)).getValue().longValue());
                fields.put("startAtEpoch", ((Uint64) v.get(4)).getValue().longValue());
                fields.put("digest", hex((Bytes32) v.get(5)));
            }
            case DONATION -> {
                fields.put("amount", ((Uint256) v.get(1)).getValue().longValue());
                fields.put("donor", v.get(2).getValue().toString());
                fields.put("donatedAtEpoch", ((Uint64) v.get(3)).getValue().longValue());
                fields.put("digest", hex((Bytes32) v.get(4)));
            }
            case EXPENSE, REVERSAL -> {
                fields.put("amount", ((Uint256) v.get(1)).getValue().longValue());
                fields.put("occurredAtEpoch", ((Uint64) v.get(2)).getValue().longValue());
                fields.put("proofDigest", hex((Bytes32) v.get(3)));
                String original = hex((Bytes32) v.get(4));
                if (!Bytes32.DEFAULT.equals(v.get(4))) {
                    fields.put("originalKey", original);
                }
                fields.put("digest", hex((Bytes32) v.get(5)));
                fields.put("reversed", ((Bool) v.get(6)).getValue());
            }
        }
        return fields;
    }

    /** 编码为 eth_call / eth_sendTransaction 的 data 字段。 */
    public static String encode(Function function) {
        return FunctionEncoder.encode(function);
    }

    private static Bytes32 bytes32(Object raw, String field) {
        if (raw == null) {
            throw new IllegalArgumentException("上链参数缺少 " + field);
        }
        String hex = raw.toString();
        String clean = Numeric.cleanHexPrefix(hex);
        if (clean.length() != 64 || !clean.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException(field + " 不是 32 字节十六进制: " + hex);
        }
        return new Bytes32(Numeric.hexStringToByteArray(hex));
    }

    private static String hex(Bytes32 value) {
        return Numeric.toHexString(value.getValue());
    }

    private static long num(Object raw, String field) {
        if (raw instanceof Number n) {
            return n.longValue();
        }
        if (raw == null) {
            throw new IllegalArgumentException("上链参数缺少 " + field);
        }
        try {
            return Long.parseLong(raw.toString());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(field + " 不是整数: " + raw, ex);
        }
    }

    private static String str(Object raw) {
        return raw == null ? null : raw.toString();
    }

    private static String requiredStr(Object raw, String field) {
        String value = str(raw);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("上链参数缺少 " + field);
        }
        return value;
    }
}
