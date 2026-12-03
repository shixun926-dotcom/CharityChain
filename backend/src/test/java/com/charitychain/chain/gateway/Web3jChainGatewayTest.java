package com.charitychain.chain.gateway;

import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.web3j.ResolvedChainConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.datatypes.Bool;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.Request;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.response.TransactionReceiptProcessor;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 网关行为测试：幂等预检、真实回执、错误分类；不连接节点。 */
class Web3jChainGatewayTest {

    private static final String PRIVATE_KEY =
            "0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80";
    private static final String CONTRACT = "0x5FbDB2315678afecb367f032d93F642f64180aa3";

    private Web3j web3j;
    private TransactionManager transactionManager;
    private ContractGasProvider gasProvider;
    private TransactionReceiptProcessor receiptProcessor;
    private BlockchainTxMapper txMapper;
    private ResolvedChainConfig config;
    private Credentials credentials;
    private Web3jChainGateway gateway;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        web3j = mock(Web3j.class);
        transactionManager = mock(TransactionManager.class);
        gasProvider = mock(ContractGasProvider.class);
        receiptProcessor = mock(TransactionReceiptProcessor.class);
        txMapper = mock(BlockchainTxMapper.class);
        config = new ResolvedChainConfig(CONTRACT, 31337L, "http://127.0.0.1:8545",
                BigInteger.valueOf(2_000_000_000L), BigInteger.valueOf(3_000_000L), 30L);
        credentials = Credentials.create(PRIVATE_KEY);
        gateway = new Web3jChainGateway(web3j, transactionManager, gasProvider, receiptProcessor,
                config, txMapper, new ObjectMapper(), credentials);
    }

    @Test
    void sendsTransactionAndReturnsReceiptWithRealAddresses() throws Exception {
        stubExists(false);
        EthSendTransaction sendResponse = mock(EthSendTransaction.class);
        when(sendResponse.hasError()).thenReturn(false);
        when(sendResponse.getResult()).thenReturn("0x" + "ab".repeat(32));
        when(transactionManager.sendTransaction(any(), any(), anyString(), anyString(), any()))
                .thenReturn(sendResponse);
        when(gasProvider.getGasPrice()).thenReturn(BigInteger.TEN);
        when(gasProvider.getGasLimit()).thenReturn(BigInteger.valueOf(30_000L));

        TransactionReceipt receipt = mock(TransactionReceipt.class);
        when(receipt.isStatusOK()).thenReturn(true);
        when(receipt.getBlockNumber()).thenReturn(BigInteger.valueOf(88L));
        when(receiptProcessor.waitForTransactionReceipt(anyString())).thenReturn(receipt);

        ChainCallResult result = gateway.send(donationTask());

        assertThat(result.txHash()).isEqualTo("0x" + "ab".repeat(32));
        assertThat(result.blockNumber()).isEqualTo(88L);
        assertThat(result.contractAddress()).isEqualTo(CONTRACT);
        assertThat(result.fromAddress()).isEqualTo(credentials.getAddress());
        verify(transactionManager).sendTransaction(any(), any(), anyString(), anyString(), any());
    }

    @Test
    void existingRecordReusesLocalReceiptWithoutSendingTransaction() throws Exception {
        stubExists(true);
        BlockchainTransaction tx = new BlockchainTransaction();
        tx.setTxHash("0x" + "cd".repeat(32));
        tx.setBlockNumber(42L);
        tx.setContractAddress(CONTRACT);
        tx.setFromAddress(credentials.getAddress());
        when(txMapper.selectSuccessByBiz("DONATION", "DON2026120300001")).thenReturn(tx);

        ChainCallResult result = gateway.send(donationTask());

        assertThat(result.txHash()).isEqualTo(tx.getTxHash());
        assertThat(result.blockNumber()).isEqualTo(42L);
        verify(transactionManager, never()).sendTransaction(any(), any(), anyString(), anyString(), any());
    }

    @Test
    void existingRecordWithoutLocalReceiptIsPermanent() throws Exception {
        stubExists(true);
        when(txMapper.selectSuccessByBiz("DONATION", "DON2026120300001")).thenReturn(null);

        assertThatThrownBy(() -> gateway.send(donationTask()))
                .isInstanceOf(ChainCallException.class)
                .satisfies(ex -> assertThat(((ChainCallException) ex).getType())
                        .isEqualTo(ChainCallException.Type.PERMANENT));
    }

    @Test
    void precheckFailureIsTransientAndNeverAssumesAbsence() throws Exception {
        Request<?, EthCall> request = mock(Request.class);
        Mockito.doReturn(request).when(web3j).ethCall(any(), any());
        when(request.send()).thenThrow(new IllegalStateException("connection refused"));

        assertThatThrownBy(() -> gateway.send(donationTask()))
                .isInstanceOf(ChainCallException.class)
                .satisfies(ex -> assertThat(((ChainCallException) ex).getType())
                        .isEqualTo(ChainCallException.Type.TRANSIENT));
        verify(transactionManager, never()).sendTransaction(any(), any(), anyString(), anyString(), any());
    }

    @Test
    void revertedReceiptIsPermanent() throws Exception {
        stubExists(false);
        EthSendTransaction sendResponse = mock(EthSendTransaction.class);
        when(sendResponse.hasError()).thenReturn(false);
        when(sendResponse.getResult()).thenReturn("0x" + "ab".repeat(32));
        when(transactionManager.sendTransaction(any(), any(), anyString(), anyString(), any()))
                .thenReturn(sendResponse);
        when(gasProvider.getGasPrice()).thenReturn(BigInteger.TEN);
        when(gasProvider.getGasLimit()).thenReturn(BigInteger.valueOf(30_000L));

        TransactionReceipt receipt = mock(TransactionReceipt.class);
        when(receipt.isStatusOK()).thenReturn(false);
        when(receipt.getRevertReason()).thenReturn("InsufficientBalance");
        when(receiptProcessor.waitForTransactionReceipt(anyString())).thenReturn(receipt);

        assertThatThrownBy(() -> gateway.send(donationTask()))
                .isInstanceOf(ChainCallException.class)
                .hasMessageContaining("InsufficientBalance")
                .satisfies(ex -> assertThat(((ChainCallException) ex).getType())
                        .isEqualTo(ChainCallException.Type.PERMANENT));
    }

    @Test
    void classifiesPermanentAndTransientErrors() {
        assertThat(Web3jChainGateway.classify("insufficient funds for gas"))
                .isEqualTo(ChainCallException.Type.PERMANENT);
        assertThat(Web3jChainGateway.classify("execution reverted: NotOperator"))
                .isEqualTo(ChainCallException.Type.PERMANENT);
        assertThat(Web3jChainGateway.classify("connection refused"))
                .isEqualTo(ChainCallException.Type.TRANSIENT);
        assertThat(Web3jChainGateway.classify("read timed out"))
                .isEqualTo(ChainCallException.Type.TRANSIENT);
        assertThat(Web3jChainGateway.classify(null))
                .isEqualTo(ChainCallException.Type.TRANSIENT);
    }

    @SuppressWarnings("unchecked")
    private void stubExists(boolean exists) throws Exception {
        Request<?, EthCall> request = mock(Request.class);
        Mockito.doReturn(request).when(web3j).ethCall(any(), any());
        EthCall response = mock(EthCall.class);
        when(request.send()).thenReturn(response);
        when(response.hasError()).thenReturn(false);
        when(response.getValue()).thenReturn(FunctionEncoder.encodeConstructor(
                List.of(new Bool(exists))));
    }

    private static ChainTask donationTask() {
        ChainTask task = new ChainTask();
        task.setTaskNo("CT2026120300001");
        task.setBizType("DONATION");
        task.setBizNo("DON2026120300001");
        task.setRecordKey("0x" + "11".repeat(32));
        task.setPayload("""
                {"bizType":"DONATION","bizNo":"DON2026120300001","method":"donate",
                 "projectKey":"0x%s","donationKey":"0x%s","donor":"%s",
                 "amount":12345,"donatedAtEpoch":1700000000,"digest":"0x%s"}
                """.formatted("11".repeat(32), "33".repeat(32),
                "0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266", "22".repeat(32)));
        return task;
    }
}
