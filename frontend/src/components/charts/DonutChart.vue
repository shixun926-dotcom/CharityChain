<template>
  <div ref="el" class="chart" :style="{ height: `${height}px` }" />
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { PieChart } from 'echarts/charts'
import { TitleComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([PieChart, TitleComponent, TooltipComponent, CanvasRenderer])

/**
 * 环形图 —— 规范 §5.9
 *
 * 「支出分类」编码的是数据类别，但本项目整体是 Slate 单色系，
 * 因此用同一色相的明度分层（slate-700 → slate-300）而不是彩虹色；
 * 图例在右侧以「名称 + 金额 + 占比」文字呈现，颜色不是唯一识别通道。
 */
const props = defineProps({
  /** [{ name, value }]，value 单位为「元」 */
  data: { type: Array, default: () => [] },
  centerText: { type: String, default: '' },
  centerSub: { type: String, default: '' },
  height: { type: Number, default: 240 }
})

const RAMP = ['#334155', '#64748b', '#94a3b8', '#cbd5e1', '#e2e8f0']

const el = ref(null)
let chart = null

function buildOption() {
  return {
    color: RAMP,
    tooltip: {
      trigger: 'item',
      backgroundColor: '#ffffff',
      borderColor: '#e6e8ef',
      borderWidth: 1,
      padding: [8, 12],
      textStyle: { color: '#171a21', fontSize: 12 },
      extraCssText: 'box-shadow: 0 6px 20px rgba(20,24,40,.07); border-radius: 8px;',
      formatter: (p) => `${p.name}<br/><b>¥${Number(p.value).toLocaleString('zh-CN')}</b> · ${p.percent}%`
    },
    title: {
      text: props.centerText,
      subtext: props.centerSub,
      left: 'center',
      top: '40%',
      textAlign: 'center',
      textStyle: { fontSize: 18, fontWeight: 700, color: '#171a21' },
      subtextStyle: { fontSize: 11, color: '#94a3b8' },
      itemGap: 4
    },
    series: [
      {
        type: 'pie',
        radius: ['58%', '78%'],
        center: ['50%', '50%'],
        avoidLabelOverlap: true,
        label: { show: false },
        labelLine: { show: false },
        itemStyle: { borderColor: '#ffffff', borderWidth: 2 },
        emphasis: { scale: true, scaleSize: 4 },
        data: props.data
      }
    ]
  }
}

function render() {
  if (!chart) return
  chart.setOption(buildOption(), true)
}

function resize() {
  chart?.resize()
}

onMounted(() => {
  chart = echarts.init(el.value)
  render()
  window.addEventListener('resize', resize)
})

watch(() => props.data, render, { deep: true })

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
.chart {
  width: 100%;
}
</style>
