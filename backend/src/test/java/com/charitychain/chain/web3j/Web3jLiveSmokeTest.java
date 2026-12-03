package com.charitychain.chain.web3j;

import com.charitychain.chain.entity.ChainTask;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.util.Keccak256;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Bool;
import org.web3j.abi.datatypes.Function;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;

import java.io.InputStream;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实链冒烟：本地节点部署合约后，验证「编码 → 发交易 → 等回执 → 读回」闭环（R-02）。
 *
 * <p>默认跳过，避免普通单测依赖节点。启动 Hardhat/Anvil 并部署后执行：</p>
 * <pre>
 *   RUN_LIVE_CHAIN_TEST=true mvn -Dtest=Web3jLiveSmokeTest test
 * </pre>
 * 私钥默认取 Hardhat #0 测试账户，仅用于本地链。
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_CHAIN_TEST", matches = "true")
class Web3jLiveSmokeTest {

    private static final String DEFAULT_KEY =
            "0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80";

    @Test
    void writeAndReadProjectOnRealChain() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        JsonNode deployment;
        try (InputStream in = new ClassPathResource("chain/deployment.json").getInputStream()) {
            deployment = mapper.readTree(in);
        }
        String address = deployment.path("address").asText();
        String rpc = System.getenv().getOrDefault("CHAIN_RPC_URL", "http://127.0.0.1:8545");
        BigInteger gasPrice = BigInteger.valueOf(2_000_000_000L);
        BigInteger gasLimit = BigInteger.valueOf(3_000_000L);

        Web3j web3j = Web3j.build(new HttpService(rpc));
        Credentials credentials = Credentials.create(System.getenv()
                .getOrDefault("CHAIN_OPERATOR_PRIVATE_KEY", DEFAULT_KEY));
        RawTransactionManager manager = new RawTransactionManager(web3j, credentials, 31337L);
        var receipts = new PollingTransactionReceiptProcessor(web3j, 1_000L, 30);

        // 运营方授权（deploy.js 不设置 operator）
        Function isOperator = new Function("operators", List.of(new Address(credentials.getAddress())),
                List.of(TypeReference.create(Bool.class)));
        EthCall operatorCall = web3j.ethCall(Transaction.createEthCallTransaction(null, address,
                FunctionEncoder.encode(isOperator)), DefaultBlockParameterName.LATEST).send();
        if (!ContractFunctions.decodeExists(operatorCall.getValue())) {
            Function grant = new Function("setOperator",
                    List.of(new Address(credentials.getAddress()), new Bool(true)), List.of());
            String hash = manager.sendTransaction(gasPrice, gasLimit, address,
                    FunctionEncoder.encode(grant), BigInteger.ZERO).getResult();
            assertThat(receipts.waitForTransactionReceipt(hash).isStatusOK()).isTrue();
        }

        String bizNo = "SMOKE" + System.currentTimeMillis();
        String digest = "0x" + "ab".repeat(32);
        long target = 123_456L;
        long start = System.currentTimeMillis() / 1000L;

        ChainTask task = new ChainTask();
        task.setRecordKey("0x" + Keccak256.hashHex(bizNo));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("method", "createProject");
        payload.put("bizNo", bizNo);
        payload.put("targetAmount", target);
        payload.put("startAtEpoch", start);
        payload.put("digest", digest);

        String txHash = manager.sendTransaction(gasPrice, gasLimit, address,
                ContractFunctions.encode(ContractFunctions.writeFunction(task, payload)),
                BigInteger.ZERO).getResult();
        TransactionReceipt receipt = receipts.waitForTransactionReceipt(txHash);
        assertThat(receipt.isStatusOK()).as(receipt.getRevertReason()).isTrue();

        EthCall read = web3j.ethCall(Transaction.createEthCallTransaction(null, address,
                ContractFunctions.encode(ContractFunctions.readFunction(RecordType.PROJECT, task.getRecordKey()))),
                DefaultBlockParameterName.LATEST).send();
        Map<String, Object> fields = ContractFunctions.decodeRead(RecordType.PROJECT, read.getValue());
        assertThat(fields.get("bizNo")).isEqualTo(bizNo);
        assertThat(fields.get("targetAmount")).isEqualTo(target);
        assertThat(fields.get("startAtEpoch")).isEqualTo(start);
        assertThat(fields.get("digest")).isEqualTo(digest);
        System.out.println("[live-smoke] project=" + bizNo + " tx=" + txHash + " block=" + receipt.getBlockNumber());
        web3j.shutdown();
    }
}
