package com.charitychain.chain.web3j;

import com.charitychain.chain.entity.ChainTask;
import com.charitychain.common.constant.RecordType;
import org.junit.jupiter.api.Test;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Bool;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.abi.datatypes.generated.Uint64;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ABI 编解码纯函数测试：不需要节点，守住合约 4 写 4 读的参数顺序与口径。 */
class ContractFunctionsTest {

    private static final String KEY = "0x" + "11".repeat(32);
    private static final String DIGEST = "0x" + "22".repeat(32);
    private static final String KEY2 = "0x" + "33".repeat(32);
    private static final String DONOR = "0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266";

    @Test
    void createProjectUsesTaskRecordKeyAndPayloadFields() {
        ChainTask task = new ChainTask();
        task.setRecordKey(KEY);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("method", "createProject");
        payload.put("bizNo", "PRJ2026120200001");
        payload.put("targetAmount", 1_000_000L);
        payload.put("startAtEpoch", 1_764_000_000L);
        payload.put("digest", DIGEST);

        Function fn = ContractFunctions.writeFunction(task, payload);
        assertThat(fn.getName()).isEqualTo("createProject");
        assertThat(fn.getInputParameters()).hasSize(5);
        assertThat(ContractFunctions.encode(fn)).startsWith("0x").hasSizeGreaterThan(10);
        // projectKey 必须来自任务的不可变 recordKey，而不是 payload 可改字段
        assertThat(((Bytes32) fn.getInputParameters().get(0)).getValue())
                .isEqualTo(Numeric.hexStringToByteArray(KEY));
        assertThat(fn.getInputParameters().get(1)).isEqualTo(new Utf8String("PRJ2026120200001"));
        assertThat(((Uint256) fn.getInputParameters().get(2)).getValue())
                .isEqualTo(BigInteger.valueOf(1_000_000L));
        assertThat(((Uint64) fn.getInputParameters().get(3)).getValue())
                .isEqualTo(BigInteger.valueOf(1_764_000_000L));
    }

    @Test
    void donateAndExpenseAndReversalBuildExpectedInputCounts() {
        ChainTask task = new ChainTask();
        task.setRecordKey(KEY);

        Map<String, Object> donation = new LinkedHashMap<>();
        donation.put("method", "donate");
        donation.put("projectKey", KEY);
        donation.put("donationKey", KEY2);
        donation.put("donor", DONOR);
        donation.put("amount", 12_345L);
        donation.put("donatedAtEpoch", 1_700_000_000L);
        donation.put("digest", DIGEST);
        Function donate = ContractFunctions.writeFunction(task, donation);
        assertThat(donate.getName()).isEqualTo("donate");
        assertThat(donate.getInputParameters()).hasSize(6);
        assertThat(((Address) donate.getInputParameters().get(2)).getValue())
                .isEqualTo(DONOR.toLowerCase());
        assertThat(((Uint256) donate.getInputParameters().get(3)).getValue())
                .isEqualTo(BigInteger.valueOf(12_345L));

        Map<String, Object> expense = new LinkedHashMap<>();
        expense.put("method", "recordExpense");
        expense.put("projectKey", KEY);
        expense.put("expenseKey", KEY2);
        expense.put("amount", 5_000L);
        expense.put("occurredAtEpoch", 1_700_000_100L);
        expense.put("category", "TRANSPORT");
        expense.put("digest", DIGEST);
        Function recordExpense = ContractFunctions.writeFunction(task, expense);
        assertThat(recordExpense.getName()).isEqualTo("recordExpense");
        assertThat(recordExpense.getInputParameters()).hasSize(6);
        // 阶段二 payload 无 proofDigest，必须可降级为 bytes32(0)，不阻断上链
        assertThat(recordExpense.getInputParameters().get(4)).isEqualTo(Bytes32.DEFAULT);

        Map<String, Object> reversal = new LinkedHashMap<>();
        reversal.put("method", "reverseExpense");
        reversal.put("projectKey", KEY);
        reversal.put("reversalKey", KEY2);
        reversal.put("originalKey", DIGEST);
        reversal.put("occurredAtEpoch", 1_700_000_200L);
        reversal.put("digest", DIGEST);
        Function reverse = ContractFunctions.writeFunction(task, reversal);
        assertThat(reverse.getName()).isEqualTo("reverseExpense");
        assertThat(reverse.getInputParameters()).hasSize(5);
    }

    @Test
    void decodeDonationReadMatchesPayloadFieldNames() {
        String encoded = FunctionEncoder.encodeConstructor(List.of(
                bytes32(KEY), new Uint256(9_999L), new Address(DONOR),
                new Uint64(1_700_000_000L), bytes32(DIGEST)));
        Map<String, Object> fields = ContractFunctions.decodeRead(RecordType.DONATION, encoded);
        assertThat(fields.get("amount")).isEqualTo(9_999L);
        assertThat(fields.get("donatedAtEpoch")).isEqualTo(1_700_000_000L);
        assertThat(fields.get("donor").toString()).isEqualToIgnoringCase(DONOR);
        assertThat(fields.get("digest")).isEqualTo(DIGEST);
    }

    @Test
    void decodeExpenseAndReversalKeepsOriginalKey() {
        String expenseEncoded = FunctionEncoder.encodeConstructor(List.of(
                bytes32(KEY), new Uint256(500L), new Uint64(1_700_000_000L),
                bytes32(KEY2), Bytes32.DEFAULT, bytes32(DIGEST), new Bool(false)));
        Map<String, Object> expense = ContractFunctions.decodeRead(RecordType.EXPENSE, expenseEncoded);
        assertThat(expense.get("amount")).isEqualTo(500L);
        assertThat(expense.get("occurredAtEpoch")).isEqualTo(1_700_000_000L);
        assertThat(expense).doesNotContainKey("originalKey");
        assertThat(expense.get("reversed")).isEqualTo(false);

        String reversalEncoded = FunctionEncoder.encodeConstructor(List.of(
                bytes32(KEY), new Uint256(500L), new Uint64(1_700_000_001L),
                Bytes32.DEFAULT, bytes32(KEY2), bytes32(DIGEST), new Bool(false)));
        Map<String, Object> reversal = ContractFunctions.decodeRead(RecordType.REVERSAL, reversalEncoded);
        assertThat(reversal.get("originalKey")).isEqualTo(KEY2);
        assertThat(reversal.get("digest")).isEqualTo(DIGEST);
    }

    @Test
    void decodeProjectReadKeepsTargetAndStart() {
        String encoded = FunctionEncoder.encodeConstructor(List.of(
                new Utf8String("PRJ1"), new Uint256(77_000L), new Uint256(1_000L),
                new Uint256(76_000L), new Uint64(1_700_000_000L), bytes32(DIGEST)));
        Map<String, Object> fields = ContractFunctions.decodeRead(RecordType.PROJECT, encoded);
        assertThat(fields.get("bizNo")).isEqualTo("PRJ1");
        assertThat(fields.get("targetAmount")).isEqualTo(77_000L);
        assertThat(fields.get("startAtEpoch")).isEqualTo(1_700_000_000L);
        assertThat(fields.get("digest")).isEqualTo(DIGEST);
    }

    @Test
    void decodeExistsAndRecordTypeCodes() {
        String yes = FunctionEncoder.encodeConstructor(List.of(new Bool(true)));
        String no = FunctionEncoder.encodeConstructor(List.of(new Bool(false)));
        assertThat(ContractFunctions.decodeExists(yes)).isTrue();
        assertThat(ContractFunctions.decodeExists(no)).isFalse();
        assertThat(ContractFunctions.decodeExists(null)).isFalse();

        assertThat(ContractFunctions.recordTypeCode(RecordType.PROJECT)).isZero();
        assertThat(ContractFunctions.recordTypeCode(RecordType.DONATION)).isEqualTo(1);
        assertThat(ContractFunctions.recordTypeCode(RecordType.EXPENSE)).isEqualTo(2);
        assertThat(ContractFunctions.recordTypeCode(RecordType.REVERSAL)).isEqualTo(2);
        assertThat(ContractFunctions.recordExistsFunction(RecordType.DONATION, KEY).getName())
                .isEqualTo("recordExists");
    }

    @Test
    void invalidBytes32IsRejectedEarly() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("method", "donate");
        payload.put("projectKey", "not-a-key");
        ChainTask task = new ChainTask();
        assertThatThrownBy(() -> ContractFunctions.writeFunction(task, payload))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("projectKey");
    }

    private static Bytes32 bytes32(String hex) {
        return new Bytes32(Numeric.hexStringToByteArray(hex));
    }
}
