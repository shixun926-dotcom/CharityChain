<template>
  <div ref="el" class="chart" :style="{ height: `${height}px` }" />
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { fenToYuan } from '@/utils/money'

echarts.use([LineChart, GridComponent, TooltipComponent, CanvasRenderer])

/**
 * 捐赠趋势图 —— 规范 §5.9
 *
 * 单序列只用同色系：线 --slate-500，面积用同色低透明度。
 * 禁止彩虹色序列、禁止渐变填充柱、禁止 3D。
 * 网格线用 --line-2，且不画垂直网格。
 */
const props = defineProps({
  data: { type: Array, default: () => [] },
  height: { type: Number, default: 220 }
})

const el = ref(null)
let chart = null

function buildOption() {
  const dates = props.data.map((d) => d.date?.slice(5) || '')
  const amounts = props.data.map((d) => Number(fenToYuan(d.amount).toFixed(0)))

  return {
    grid: { left: 8, right: 8, top: 16, bottom: 4, containLabel: true },
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#ffffff',
      borderColor: '#e6e8ef',
      borderWidth: 1,
      padding: [8, 12],
      textStyle: { color: '#171a21', fontSize: 12 },
      extraCssText: 'box-shadow: 0 6px 20px rgba(20,24,40,.07); border-radius: 8px;',
      formatter: (params) => {
        const p = params[0]
        return `<div style="color:#64748b;font-size:11px;margin-bottom:2px">${p.axisValue}</div>
                <div style="font-weight:600">¥${Number(p.value).toLocaleString('zh-CN')}</div>`
      }
    },
    xAxis: {
      type: 'category',
      data: dates,
      boundaryGap: false,
      axisLine: { lineStyle: { color: '#e6e8ef' } },
      axisTick: { show: false },
      axisLabel: { color: '#94a3b8', fontSize: 11, interval: 'auto' }
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f0f2f7' } },
      axisLabel: {
        color: '#94a3b8',
        fontSize: 11,
        formatter: (v) => (v >= 10000 ? `${v / 10000}万` : v)
      }
    },
    series: [
      {
        type: 'line',
        data: amounts,
        smooth: 0.32,
        symbol: 'circle',
        symbolSize: 6,
        showSymbol: false,
        lineStyle: { color: '#64748b', width: 2 },
        itemStyle: { color: '#64748b', borderColor: '#ffffff', borderWidth: 2 },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(100,116,139,0.18)' },
            { offset: 1, color: 'rgba(100,116,139,0.01)' }
          ])
        },
        emphasis: { focus: 'series' }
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
