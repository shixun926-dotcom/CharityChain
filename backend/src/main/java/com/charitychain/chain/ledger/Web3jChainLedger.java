package com.charitychain.chain.ledger;

import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.web3j.ContractFunctions;
import com.charitychain.chain.web3j.ResolvedChainConfig;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.util.Keccak256;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;

import java.util.Map;

/**
 * 真实链存证读取（{@code app.chain.gateway-mode=web3j}）。
 *
 * <p>直接 {@code eth_call} 合约的 getProjectInfo / getDonation / getExpense，
 * 用与写入侧同一套 ABI 编解码（{@link ContractFunctions}）。验证服务只见
 * {@link ChainLedger}，因此从 Mock 切到真链时 API-62/63/64 无需改动。</p>
 *
 * <p>交易哈希与确认时间取自本地成功回执表（与 Mock 账本一致）：合约存的是业务时间，
 * 不是回执时间，展示「链上确认时间」必须用回执。</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.chain", name = "gateway-mode", havingValue = "web3j")
public class Web3jChainLedger implements ChainLedger {

    private static final Logger log = LoggerFactory.getLogger(Web3jChainLedger.class);

    private final Web3j web3j;
    private final ResolvedChainConfig config;
    private final BlockchainTxMapper txMapper;

    public Web3jChainLedger(Web3j web3j, ResolvedChainConfig config, BlockchainTxMapper txMapper) {
        this.web3j = web3j;
        this.config = config;
        this.txMapper = txMapper;
    }

    @Override
    public OnChainRecord read(RecordType type, String bizNo) {
        String key = "0x" + Keccak256.hashHex(bizNo);
        String encoded = call(ContractFunctions.readFunction(type, key));
        if (encoded == null) {
            return null;
        }
        Map<String, Object> fields = ContractFunctions.decodeRead(type, encoded);
        Object digest = fields.get("digest");
        if (digest == null || digest.toString().isBlank()) {
            return null;
        }

        BlockchainTransaction tx = txMapper.selectSuccessByBiz(type.name(), bizNo);
        String txHash = tx == null ? null : tx.getTxHash();
        return new OnChainRecord(digest.toString(), tx == null ? null : tx.getConfirmedAt(),
                txHash, fields);
    }

    /** 返回 null 表示链上确实无此记录；节点/网络异常向上抛，避免误报 NOT_ON_CHAIN。 */
    private String call(org.web3j.abi.datatypes.Function function) {
        try {
            EthCall response = web3j.ethCall(
                    Transaction.createEthCallTransaction(null, config.contractAddress(),
                            ContractFunctions.encode(function)),
                    DefaultBlockParameterName.LATEST).send();
            if (response.hasError()) {
                String message = response.getError().getMessage();
                if (message != null && message.toLowerCase().contains("revert")) {
                    return null; // 合约的 get* 对不存在的 key 会 revert RecordNotFound
                }
                throw new IllegalStateException("链上读取失败: " + message);
            }
            String value = response.getValue();
            if (value == null || value.isBlank() || "0x".equals(value)) {
                return null;
            }
            return value;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("[web3j] 读链失败 method={}: {}", function.getName(), ex.getMessage());
            throw new IllegalStateException("链上读取失败: " + ex.getMessage(), ex);
        }
    }
}
