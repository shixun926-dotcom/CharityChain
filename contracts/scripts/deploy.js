const hre = require("hardhat");
const fs = require("fs");
const path = require("path");

/**
 * 部署 CharityChain 合约，并把部署信息与 ABI 写入后端可读位置。
 * 对应设计文档 5.7.1。
 */
async function main() {
  const [deployer] = await hre.ethers.getSigners();
  console.log("部署账户:", deployer.address);

  const Factory = await hre.ethers.getContractFactory("CharityChain");
  const contract = await Factory.deploy();
  await contract.waitForDeployment();

  const address = await contract.getAddress();
  const chainId = (await hre.ethers.provider.getNetwork()).chainId;
  const blockNumber = await hre.ethers.provider.getBlockNumber();
  const balance = await hre.ethers.provider.getBalance(deployer.address);

  console.log("合约地址:", address);
  console.log("chainId:", chainId.toString());
  console.log("区块高度:", blockNumber);
  console.log("部署账户余额:", hre.ethers.formatEther(balance), "ETH");

  // ---- 产物写入后端可读位置，避免手工复制地址出错 ----
  const outDir = path.resolve(__dirname, "../../backend/src/main/resources/chain");
  fs.mkdirSync(outDir, { recursive: true });

  const deployment = {
    address,
    chainId: chainId.toString(),
    deployedAt: new Date().toISOString(),
    deployer: deployer.address,
    blockNumber,
    network: hre.network.name,
  };
  fs.writeFileSync(path.join(outDir, "deployment.json"), JSON.stringify(deployment, null, 2) + "\n");

  // 后端运行期校验摘要与解码 revert 原因都需要 ABI
  const artifact = await hre.artifacts.readArtifact("CharityChain");
  fs.writeFileSync(path.join(outDir, "CharityChain.abi"), JSON.stringify(artifact.abi, null, 2) + "\n");

  console.log("\n已写入:");
  console.log("  " + path.join(outDir, "deployment.json"));
  console.log("  " + path.join(outDir, "CharityChain.abi"));
  console.log("\n请确认 .env 中 CHAIN_CONTRACT_ADDRESS=" + address);
}

main().catch((err) => {
  console.error(err);
  process.exitCode = 1;
});
