import { formatDecimalDisplay, formatGroupedDecimalDisplay } from '@/utils/numberDisplay'
import type { EChartsOption } from 'echarts'
import { formatDisplayDate } from '@/utils/dateDisplay'
import type {
  CostStructureResult,
  ProjectStatusResult,
  ReceiptTrendResult
} from '@/api/project/dashboard'
import {
  formatMoney,
  getStatusLabel,
  getStructureLabel,
  toNumber
} from './dashboardFormat.mjs'

const textColor = '#637083'
const strongTextColor = '#14263d'
const gridLine = '#e7edf4'
const colors = ['#2878e8', '#d8a43f', '#2f936f', '#c95f4b', '#7d6bb3', '#7a8a96']

const getMotion = () => {
  const reduceMotion =
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  return {
    animation: !reduceMotion,
    animationDuration: reduceMotion ? 0 : 620,
    animationEasing: 'cubicOut' as const
  }
}

const tooltipSurface = {
  backgroundColor: '#ffffff',
  borderColor: '#dfe6ef',
  borderWidth: 1,
  padding: [9, 11],
  textStyle: { color: strongTextColor, fontSize: 11 },
  extraCssText: 'box-shadow: 0 10px 28px rgba(20, 38, 61, 0.12); border-radius: 8px;'
}

export const createStatusOptions = (data?: ProjectStatusResult): EChartsOption => ({
  ...getMotion(),
  color: colors,
  title: {
    text: String(toNumber(data?.totalProjectCount)),
    subtext: '项目总数',
    left: 'center',
    top: '31%',
    textStyle: { color: strongTextColor, fontSize: 23, fontWeight: 700 },
    subtextStyle: { color: textColor, fontSize: 10, lineHeight: 18 }
  },
  tooltip: {
    ...tooltipSurface,
    trigger: 'item',
    formatter: '{b}<br/>{c} 个项目'
  },
  legend: {
    bottom: 0,
    left: 'center',
    itemWidth: 8,
    itemHeight: 8,
    itemGap: 12,
    textStyle: { color: textColor, fontSize: 10 }
  },
  series: [
    {
      name: '项目状态',
      type: 'pie',
      radius: ['54%', '72%'],
      center: ['50%', '42%'],
      padAngle: 2,
      itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 5 },
      label: { show: false },
      emphasis: { scaleSize: 6 },
      data: (data?.statusDistributionList || []).map((item) => ({
        name: getStatusLabel(item.status),
        value: toNumber(item.count)
      }))
    }
  ]
})

export const createReceiptOptions = (data?: ReceiptTrendResult): EChartsOption => ({
  ...getMotion(),
  color: ['#2878e8', '#d8a43f'],
  grid: { top: 42, right: 46, bottom: 28, left: 56 },
  legend: {
    top: 0,
    right: 0,
    itemWidth: 9,
    itemHeight: 9,
    textStyle: { color: textColor, fontSize: 10 }
  },
  tooltip: {
    ...tooltipSurface,
    trigger: 'axis',
    axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(40, 120, 232, 0.05)' } }
  },
  xAxis: {
    type: 'category',
    data: (data?.trendList || []).map((item) => formatDisplayDate(item.receiptDate, item.receiptDate == null || item.receiptDate === '' ? '-' : '日期异常')),
    axisLine: { lineStyle: { color: gridLine } },
    axisTick: { show: false },
    axisLabel: { color: textColor, fontSize: 10 }
  },
  yAxis: [
    {
      type: 'value',
      name: '金额',
      nameTextStyle: { color: textColor, fontSize: 9 },
      axisLabel: {
        color: textColor,
        fontSize: 9,
        formatter: (value: number) => formatMoney(value)
      },
      splitLine: { lineStyle: { color: gridLine, type: 'dashed' } }
    },
    {
      type: 'value',
      name: '笔数',
      minInterval: 1,
      nameTextStyle: { color: textColor, fontSize: 9 },
      axisLabel: { color: textColor, fontSize: 9 },
      splitLine: { show: false }
    }
  ],
  series: [
    {
      name: '到账金额',
      type: 'bar',
      barMaxWidth: 22,
      itemStyle: {
        borderRadius: [5, 5, 0, 0],
        color: {
          type: 'linear',
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            { offset: 0, color: '#2878e8' },
            { offset: 1, color: '#75aaf0' }
          ]
        }
      },
      tooltip: {
        valueFormatter: (value) => `¥ ${formatGroupedDecimalDisplay(value)}`
      },
      data: (data?.trendList || []).map((item) => toNumber(item.receiptAmount))
    },
    {
      name: '到账笔数',
      type: 'line',
      yAxisIndex: 1,
      smooth: 0.35,
      symbol: 'circle',
      symbolSize: 6,
      lineStyle: { width: 2, color: '#d8a43f' },
      itemStyle: { color: '#d8a43f', borderColor: '#fff', borderWidth: 2 },
      tooltip: {
        valueFormatter: (value) => `${toNumber(value)} 笔`
      },
      data: (data?.trendList || []).map((item) => toNumber(item.receiptCount))
    }
  ]
})

export const createCostOptions = (data?: CostStructureResult): EChartsOption => ({
  ...getMotion(),
  color: colors,
  tooltip: {
    ...tooltipSurface,
    trigger: 'item',
    renderMode: 'richText',
    formatter: (params) => {
      const item = Array.isArray(params) ? params[0] : params
      const total = (data?.costTypeStructureList || []).reduce((sum, row) => sum + toNumber(row.amount), 0)
      const percent = total > 0 ? toNumber(item.value) / total * 100 : 0
      return `${item.name}\n¥ ${formatGroupedDecimalDisplay(item.value)}（${formatDecimalDisplay(percent)}%）`
    }
  },
  legend: {
    type: 'scroll',
    bottom: 0,
    left: 'center',
    itemWidth: 8,
    itemHeight: 8,
    textStyle: { color: textColor, fontSize: 10 }
  },
  series: [
    {
      name: '成本构成',
      type: 'pie',
      radius: ['47%', '70%'],
      center: ['50%', '42%'],
      padAngle: 2,
      itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 5 },
      label: { color: textColor, formatter: (item) => {
        const total = (data?.costTypeStructureList || []).reduce((sum, row) => sum + toNumber(row.amount), 0)
        return `${item.name}\n${formatDecimalDisplay(total > 0 ? toNumber(item.value) / total * 100 : 0)}%`
      }, fontSize: 9 },
      labelLine: { length: 8, length2: 5, lineStyle: { color: '#c9d3df' } },
      data: (data?.costTypeStructureList || []).map((item) => ({
        name: getStructureLabel(item.structureType),
        value: toNumber(item.amount)
      }))
    }
  ]
})
