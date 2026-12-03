package com.charitychain.chain.gateway;

import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.web3j.ContractFunctions;
import com.charitychain.chain.web3j.ResolvedChainConfig;
import com.charitychain.common.constant.RecordType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.web3j.abi.datatypes.Function;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.response.TransactionReceiptProcessor;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Map;

/**
 * 真实链写入网关（{@code app.chain.gateway-mode=web3j}，文档 4.5 / 8.4）。
 *
 * <p>实现了 {@link ChainGateway} 的<b>同一个</b> {@code send(ChainTask)} 契约：
 * 调度器的抢占、退避、业务回写完全不知道底层是 Mock 还是真实合约。所有合约调用
 * 都从这里出去（TEC-05），nonce 由单线程调度 + {@link TransactionManager} 管理。</p>
 *
 * <p>提交前做链上幂等预检：记录已存在时直接复用本地回执，避免重复写入；
 * 预检本身失败时<b>抛异常</b>而不是返回「不存在」（文档 8.4 红线）。</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.chain", name = "gateway-mode", havingValue = "web3j")
public class Web3jChainGateway implements ChainGateway {

    private static final Logger log = LoggerFactory.getLogger(Web3jChainGateway.class);

    private final Web3j web3j;
    private final TransactionManager transactionManager;
    private final ContractGasProvider gasProvider;
    private final TransactionReceiptProcessor receiptProcessor;
    private final ResolvedChainConfig config;
    private final BlockchainTxMapper txMapper;
    private final ObjectMapper objectMapper;
    private final Credentials credentials;

    public Web3jChainGateway(Web3j web3j, TransactionManager transactionManager,
                             ContractGasProvider gasProvider, TransactionReceiptProcessor receiptProcessor,
                             ResolvedChainConfig config, BlockchainTxMapper txMapper,
                             ObjectMapper objectMapper, Credentials credentials) {
        this.web3j = web3j;
        this.transactionManager = transactionManager;
        this.gasProvider = gasProvider;
        this.receiptProcessor = receiptProcessor;
        this.config = config;
        this.txMapper = txMapper;
        this.objectMapper = objectMapper;
        this.credentials = credentials;
    }

    @Override
    public ChainCallResult send(ChainTask task) {
        Map<String, Object> payload = parsePayload(task);
        Function function = ContractFunctions.writeFunction(task, payload);
        String key = task.getRecordKey();
        RecordType type = RecordType.valueOf(task.getBizType());

        if (existsOnChain(type, key)) {
            return existingReceipt(task);
        }

        String data = ContractFunctions.encode(function);
        String txHash;
        try {
            EthSendTransaction response = transactionManager.sendTransaction(
                    gasProvider.getGasPrice(), gasProvider.getGasLimit(),
                    config.contractAddress(), data, BigInteger.ZERO);
            if (response.hasError()) {
                throw new ChainCallException(classify(response.getError().getMessage()),
                        "发交易失败: " + response.getError().getMessage());
            }
            txHash = response.getResult();
            if (txHash == null || txHash.isBlank()) {
                throw new ChainCallException(ChainCallException.Type.TRANSIENT, "节点未返回交易哈希");
            }
        } catch (ChainCallException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ChainCallException(classify(ex.getMessage()), "发交易失败: " + safeMessage(ex));
        } catch (RuntimeException ex) {
            throw new ChainCallException(classify(ex.getMessage()), "发交易失败: " + safeMessage(ex));
        }

        TransactionReceipt receipt;
        try {
            receipt = receiptProcessor.waitForTransactionReceipt(txHash);
        } catch (Exception ex) {
            // 已广播但回执超时：按瞬时故障重试，调度器重推时幂等预检会识别已存在的记录
            throw new ChainCallException(ChainCallException.Type.TRANSIENT,
                    "等待回执失败 tx=" + txHash + " " + safeMessage(ex));
        }
        if (!receipt.isStatusOK()) {
            String reason = receipt.getRevertReason();
            throw new ChainCallException(ChainCallException.Type.PERMANENT,
                    "链上执行失败(revert) tx=" + txHash
                            + (reason == null || reason.isBlank() ? "" : " reason=" + reason));
        }
        long block = receipt.getBlockNumber() == null ? 0L : receipt.getBlockNumber().longValue();
        log.info("[web3j] 任务 {} 上链成功 tx={} block={} method={}",
                task.getTaskNo(), txHash, block, function.getName());
        return new ChainCallResult(txHash, block, config.contractAddress(), credentials.getAddress());
    }

    /** 链上是否已存在该记录；查询失败必须抛异常，不能当作「不存在」。 */
    private boolean existsOnChain(RecordType type, String key) {
        Function check = ContractFunctions.recordExistsFunction(type, key);
        try {
            EthCall response = web3j.ethCall(
                    Transaction.createEthCallTransaction(null, config.contractAddress(),
                            ContractFunctions.encode(check)),
                    DefaultBlockParameterName.LATEST).send();
            if (response.hasError()) {
                throw new IllegalStateException(response.getError().getMessage());
            }
            return ContractFunctions.decodeExists(response.getValue());
        } catch (Exception ex) {
            throw new ChainCallException(ChainCallException.Type.TRANSIENT,
                    "链上幂等预检失败: " + safeMessage(ex));
        }
    }

    /** 重复投递：复用本地已保存的回执；本地缺失说明状态不一致，交给人工处理。 */
    private ChainCallResult existingReceipt(ChainTask task) {
        BlockchainTransaction tx = txMapper.selectSuccessByBiz(task.getBizType(), task.getBizNo());
        if (tx == null || tx.getTxHash() == null || tx.getTxHash().isBlank()) {
            throw new ChainCallException(ChainCallException.Type.PERMANENT,
                    "链上已存在记录但本地无回执，请人工核对: " + task.getBizNo());
        }
        log.info("[web3j] 任务 {} 幂等跳过，链上已存在 tx={}", task.getTaskNo(), tx.getTxHash());
        return new ChainCallResult(tx.getTxHash(), tx.getBlockNumber() == null ? 0L : tx.getBlockNumber(),
                tx.getContractAddress(), tx.getFromAddress());
    }

    private Map<String, Object> parsePayload(ChainTask task) {
        if (task.getPayload() == null || task.getPayload().isBlank()) {
            throw new ChainCallException(ChainCallException.Type.PERMANENT, "上链 payload 缺失");
        }
        try {
            return objectMapper.readValue(task.getPayload(), new TypeReference<>() { });
        } catch (Exception ex) {
            throw new ChainCallException(ChainCallException.Type.PERMANENT, "上链 payload 解析失败");
        }
    }

    /**
     * 错误分类（文档 4.5.5）：永久错误直接 DEAD，其余按瞬时退避重试。
     * 判定规则集中在此处，便于单测与后续补充节点特有错误码。
     */
    public static ChainCallException.Type classify(String message) {
        if (message == null || message.isBlank()) {
            return ChainCallException.Type.TRANSIENT;
        }
        String m = message.toLowerCase();
        if (m.contains("insufficient funds") || m.contains("notoperator")
                || m.contains("not owner") || m.contains("recordexists")
                || m.contains("execution reverted") || m.contains("revert")
                || m.contains("invalid amount") || m.contains("projectnotfound")
                || m.contains("insufficientbalance")) {
            return ChainCallException.Type.PERMANENT;
        }
        return ChainCallException.Type.TRANSIENT;
    }

    private static String safeMessage(Exception ex) {
        String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        return msg.replaceAll("\\s+", " ").trim();
    }
}
