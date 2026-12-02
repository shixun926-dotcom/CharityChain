<template>
  <div class="chain">
    <StatusTag :code="status" :dict="DONATION_STATUS" size="small" />

    <template v-if="txHash">
      <button class="hash mono" type="button" :title="txHash" @click.stop="copy(txHash)">
        {{ shortHash }}
        <el-icon :size="12"><CopyDocument /></el-icon>
      </button>
      <span v-if="blockNumber" class="blk num">#{{ blockNumber }}</span>
    </template>

    <span v-else-if="status === 'PENDING'" class="waiting">
      <el-icon class="spin" :size="12"><Loading /></el-icon>
      上链中
    </span>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { ElMessage } from 'element-plus'
import StatusTag from './StatusTag.vue'
import { DONATION_STATUS } from '@/utils/constants'

/**
 * 上链状态 + 交易哈希
 *
 * 注意文案：PENDING 是「上链确认中」，不是「失败」，也不是「未上链」。
 * 文档 7.2 特别强调过——刚捐完就展示红色"失败"会让演示翻车。
 */
const props = defineProps({
  status: { type: String, default: 'PENDING' },
  txHash: { type: String, default: '' },
  blockNumber: { type: Number, default: 0 }
})

const shortHash = computed(() => {
  if (!props.txHash) return ''
  return `${props.txHash.slice(0, 8)}…${props.txHash.slice(-6)}`
})

async function copy(text) {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('交易哈希已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择')
  }
}
</script>

<style scoped>
.chain {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.hash {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid var(--line);
  background: var(--card);
  color: var(--slate-600);
  padding: 2px 8px;
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all 0.16s ease;
}

.hash:hover {
  border-color: #cfd4df;
  color: var(--ink);
}

.blk {
  font-size: 11px;
  color: var(--slate-500);
}

.waiting {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.spin {
  animation: rotating 1.2s linear infinite;
}

@keyframes rotating {
  to {
    transform: rotate(360deg);
  }
}
</style>
