require("@nomicfoundation/hardhat-toolbox");

/**
 * 善链 CharityChain · Hardhat 配置
 *
 * 版本锁定说明（对应设计文档 5.1）：
 *   - Hardhat 2.22.x：锁 2.x 而非 3.x，保证教程资料与插件生态可用
 *   - Solidity 0.8.20：0.8 系列内置整数溢出检查，合约里无需 SafeMath
 *
 * 本地链持久化（对应设计文档 5.7.3 / 风险 R-01）：
 *   `npx hardhat node` 是内存态，重启即丢全部链上数据。
 *   答辩前请改用持久化节点，例如：
 *     anvil --datadir ./chaindata --port 8545
 *   或：
 *     geth --dev --datadir ./chaindata --http --http.port 8545
 *   两者均在 chainId 31337 下兼容本配置（anvil 默认 31337）。
 */
module.exports = {
  solidity: {
    version: "0.8.20",
    settings: {
      optimizer: {
        enabled: true,
        runs: 200,
      },
    },
  },
  networks: {
    hardhat: {
      chainId: 31337,
    },
    localhost: {
      url: "http://127.0.0.1:8545",
      chainId: 31337,
    },
  },
  paths: {
    sources: "./contracts",
    tests: "./test",
    cache: "./cache",
    artifacts: "./artifacts",
  },
  mocha: {
    timeout: 60000,
  },
};
