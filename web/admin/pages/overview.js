import { apiGet } from '../api.js';
import { escapeHtml, formatNumber, formatDateTime, icon, renderAuditTimeline } from '../ui.js';

export const title = '总览';

const PLATFORM_COLORS = { android: '#C8A34E', ios: '#37D07A', desktop: '#6C9CFF', web: '#B58CFF', other: '#8F99B3' };
const PLATFORM_LABELS = { android: 'Android', ios: 'iOS', desktop: '桌面端', web: 'Web', other: '其他' };

function greeting() {
  const hour = new Date().getHours();
  if (hour < 6) return '夜深了';
  if (hour < 12) return '上午好';
  if (hour < 18) return '下午好';
  return '晚上好';
}

function lineChartSvg(values, labels) {
  const width = 720;
  const height = 240;
  const padLeft = 42;
  const padRight = 14;
  const padTop = 18;
  const padBottom = 32;
  const max = Math.max.apply(null, values.concat([1]));
  const niceMax = Math.ceil(max / 10) * 10 + 10;
  const x = (index) => padLeft + (index * (width - padLeft - padRight)) / Math.max(1, values.length - 1);
  const y = (value) => padTop + (1 - value / niceMax) * (height - padTop - padBottom);
  const line = values.map((value, index) => (index === 0 ? 'M' : 'L') + x(index).toFixed(1) + ',' + y(value).toFixed(1)).join(' ');
  const area = line + ' L' + x(values.length - 1).toFixed(1) + ',' + (height - padBottom) + ' L' + x(0).toFixed(1) + ',' + (height - padBottom) + ' Z';
  let grid = '';
  [0, 0.25, 0.5, 0.75, 1].forEach((ratio) => {
    const gy = padTop + ratio * (height - padTop - padBottom);
    grid += '<line x1="' + padLeft + '" y1="' + gy.toFixed(1) + '" x2="' + (width - padRight) + '" y2="' + gy.toFixed(1) + '" stroke="rgba(42,57,91,0.45)" stroke-width="1"/>';
    grid += '<text x="' + (padLeft - 8) + '" y="' + (gy + 4).toFixed(1) + '" text-anchor="end" fill="#7A86A1" font-size="10">' + formatNumber(Math.round(niceMax * (1 - ratio))) + '</text>';
  });
  let xLabels = '';
  const step = Math.max(1, Math.ceil(labels.length / 7));
  labels.forEach((label, index) => {
    if (index % step !== 0 && index !== labels.length - 1) return;
    xLabels += '<text x="' + x(index).toFixed(1) + '" y="' + (height - 10) + '" text-anchor="middle" fill="#7A86A1" font-size="10">' + escapeHtml(label) + '</text>';
  });
  let dots = '';
  values.forEach((value, index) => {
    dots += '<circle cx="' + x(index).toFixed(1) + '" cy="' + y(value).toFixed(1) + '" r="3" fill="#0E1422" stroke="#E0C06A" stroke-width="1.6"/>';
  });
  return '<svg class="chart-svg" viewBox="0 0 ' + width + ' ' + height + '" role="img" aria-label="新增用户趋势图">' +
    '<defs><linearGradient id="trendFill" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#C8A34E" stop-opacity="0.26"/><stop offset="100%" stop-color="#C8A34E" stop-opacity="0"/></linearGradient></defs>' +
    grid +
    '<path d="' + area + '" fill="url(#trendFill)"/>' +
    '<path d="' + line + '" fill="none" stroke="#E0C06A" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>' +
    dots + xLabels + '</svg>';
}

function donutSvg(breakdown, total) {
  const r = 70;
  const circumference = 2 * Math.PI * r;
  let offset = 0;
  let segments = '';
  breakdown.forEach((item) => {
    const share = total > 0 ? item.count / total : 0;
    const length = share * circumference;
    segments += '<circle cx="100" cy="100" r="' + r + '" fill="none" stroke="' + (PLATFORM_COLORS[item.platform] || '#8F99B3') + '" stroke-width="20" stroke-dasharray="' + length.toFixed(2) + ' ' + Math.max(0, circumference - length).toFixed(2) + '" stroke-dashoffset="' + (-offset).toFixed(2) + '"/>';
    offset += length;
  });
  return '<svg viewBox="0 0 200 200" role="img" aria-label="活跃会话设备分布">' +
    '<circle cx="100" cy="100" r="' + r + '" fill="none" stroke="#172137" stroke-width="20"/>' + segments + '</svg>';
}

function trendMarkup(trend, range) {
  const values = trend.slice(-range).map((point) => point.count);
  const labels = trend.slice(-range).map((point) => point.date.slice(5));
  const total = values.reduce((sum, value) => sum + value, 0);
  return '<div class="chart-total"><strong>+' + formatNumber(total) + '</strong><span>位新用户 · 近 ' + range + ' 天</span></div>' +
    '<div class="chart-wrap">' + lineChartSvg(values, labels) + '</div>';
}

export async function render(container, ctx) {
  const data = await apiGet('/api/admin/overview', null, ctx.signal);
  const counts = data.counts;
  const pendingQueue = Number(counts.pendingEmails) + Number(counts.failedEmails);
  const devicesTotal = data.deviceBreakdown.reduce((sum, item) => sum + Number(item.count), 0);
  const recent = data.recentAudit || [];
  let range = 14;

  const statusRows = [
    { dot: 'green', name: 'API 服务', meta: '本次管理接口请求成功', value: '正常' },
    { dot: counts.failedEmails > 0 ? 'red' : 'green', name: '邮件队列', meta: formatNumber(counts.pendingEmails) + ' 待发送 · ' + formatNumber(counts.failedEmails) + ' 失败', value: '只读' },
    { dot: data.syncPushEnabled ? 'green' : 'gold', name: '同步推送', meta: data.syncPushEnabled ? 'WebSocket 推送已开启' : '同步推送未开启', value: '只读' },
    { dot: counts.expiringSessions > 0 ? 'gold' : 'green', name: '会话', meta: formatNumber(counts.activeSessions) + ' 活跃 · ' + formatNumber(counts.expiringSessions) + ' 即将到期', value: '可管理' },
  ];

  let statusHtml = '';
  statusRows.forEach((row) => {
    statusHtml += '<div class="status-row"><div class="status-label"><span class="status-dot ' + row.dot + '"></span><div><div class="status-name">' + escapeHtml(row.name) + '</div><div class="status-meta">' + escapeHtml(row.meta) + '</div></div></div><div class="status-value">' + escapeHtml(row.value) + '</div></div>';
  });

  let legendHtml = '';
  data.deviceBreakdown.forEach((item) => {
    const share = devicesTotal > 0 ? (item.count / devicesTotal) * 100 : 0;
    legendHtml += '<div class="legend-row"><span class="legend-dot platform-' + escapeHtml(item.platform) + '"></span><span>' + escapeHtml(PLATFORM_LABELS[item.platform] || item.platform) + '</span><span class="value">' + formatNumber(item.count) + ' · ' + share.toFixed(1) + '%</span></div>';
  });
  if (!legendHtml) legendHtml = '<div class="empty-cell">暂无活跃会话</div>';

  const html =
    '<div class="page-head"><div><h1>总览</h1><p>一眼看清系统运行状态、数据增长与需要关注的事项。</p></div>' +
    '<div class="page-actions"><button class="btn btn-secondary" type="button" data-open-page="system">' + icon('server', 16) + '系统状态</button>' +
    '<button class="btn btn-primary" type="button" data-open-page="audit">' + icon('shield', 16) + '审计日志</button></div></div>' +
    '<div class="overview-grid">' +
      '<section class="card hero"><p class="hero-eyebrow">SYSTEM PULSE · 系统脉搏</p>' +
        '<h2>' + greeting() + '，管理员</h2>' +
        '<p class="hero-desc">API 正常响应。当前有 ' + formatNumber(counts.activeSessions) + ' 个活跃会话、' + formatNumber(counts.activeTransactions) + ' 笔有效交易；' +
        (counts.failedEmails > 0 ? formatNumber(counts.failedEmails) + ' 封邮件投递失败，已保留在队列中。' : '邮件队列没有失败记录。') + '</p>' +
        '<div class="hero-pills"><span class="pill">' + escapeHtml(data.syncPushEnabled ? '同步推送已开启' : '同步推送未开启') + '</span>' +
        '<span class="pill">邮箱白名单</span><span class="pill">敏感字段已脱敏</span></div>' +
      '</section>' +
      '<section class="card status-card"><div class="status-title"><div><h3 class="card-title">运行状态</h3><p class="card-sub">健康检查与队列积累</p></div><span class="badge badge-green">API 正常</span></div>' +
        '<div class="status-list">' + statusHtml + '</div>' +
        '<div class="status-foot"><span>更新于 ' + escapeHtml(formatDateTime(data.generatedAt)) + '</span><button class="link-btn" type="button" data-open-page="system">查看详情 ' + icon('chevronRight', 13) + '</button></div>' +
      '</section>' +
    '</div>' +
    '<div class="kpi-grid">' +
      '<section class="card kpi"><div class="kpi-top"><span>注册用户</span><span class="kpi-icon">' + icon('users', 15) + '</span></div><div class="kpi-value">' + formatNumber(counts.totalUsers) + '</div><div class="kpi-foot">今日新增 ' + formatNumber(counts.usersToday) + ' 位</div></section>' +
      '<section class="card kpi"><div class="kpi-top"><span>活跃会话</span><span class="kpi-icon">' + icon('monitor', 15) + '</span></div><div class="kpi-value">' + formatNumber(counts.activeSessions) + '</div><div class="kpi-foot">' + formatNumber(counts.expiringSessions) + ' 个将在 24 小时内到期</div></section>' +
      '<section class="card kpi"><div class="kpi-top"><span>有效交易</span><span class="kpi-icon">' + icon('receipt', 15) + '</span></div><div class="kpi-value">' + formatNumber(counts.activeTransactions) + '</div><div class="kpi-foot">今日新增 ' + formatNumber(counts.transactionsToday) + ' 笔</div></section>' +
      '<section class="card kpi"><div class="kpi-top"><span>待处理队列</span><span class="kpi-icon">' + icon('mail', 15) + '</span></div><div class="kpi-value">' + formatNumber(pendingQueue) + '</div><div class="kpi-foot">' + formatNumber(counts.pendingEmails) + ' 封待发 · ' + formatNumber(counts.failedEmails) + ' 封失败</div></section>' +
    '</div>' +
    '<div class="overview-charts">' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">新增用户</h3><p class="card-sub">注册趋势 · 按天统计</p></div><div class="chart-toolbar">' +
        '<button class="chart-range" type="button" data-range="7">近 7 天</button><button class="chart-range active" type="button" data-range="14">近 14 天</button></div></div>' +
        '<div id="trendBody">' + trendMarkup(data.registrationTrend || [], 14) + '</div>' +
      '</section>' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">活跃设备</h3><p class="card-sub">按最近活跃会话统计</p></div><span class="pill">设备分布</span></div>' +
        '<div class="donut-layout"><div class="donut">' + donutSvg(data.deviceBreakdown, devicesTotal) +
        '<div class="donut-center"><strong>' + formatNumber(devicesTotal) + '</strong><span>活跃会话</span></div></div>' +
        '<div class="legend">' + legendHtml + '</div></div>' +
      '</section>' +
    '</div>' +
    '<div class="two-col">' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">最近管理操作</h3><p class="card-sub">谁在什么时候做了什么</p></div><button class="link-btn" type="button" data-open-page="audit">全部日志 ' + icon('chevronRight', 13) + '</button></div>' +
        '<div class="card-body">' + renderAuditTimeline(recent) + '</div></section>' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">数据口径</h3><p class="card-sub">首版管理台展示范围</p></div><span class="pill">只读</span></div>' +
        '<div class="card-body"><div class="privacy-panel"><div class="privacy-panel-icon">' + icon('lock', 20) + '</div><div>' +
        '<h3>只展示可计算指标</h3><p>邮箱与 IP 由服务端脱敏后返回；交易数据只提供聚合笔数与占比，不加载用户级交易明细或金额。同步 Outbox 近 24 小时写入 ' + formatNumber(data.syncOutboxWrites24h) + ' 条提示事件，它不是投递成功率的指标。</p>' +
        '</div></div></div></section>' +
    '</div>';

  container.innerHTML = html;

  const trendBody = container.querySelector('#trendBody');
  container.querySelectorAll('[data-range]').forEach((button) => {
    button.addEventListener('click', () => {
      range = Number(button.getAttribute('data-range'));
      container.querySelectorAll('[data-range]').forEach((item) => item.classList.toggle('active', Number(item.getAttribute('data-range')) === range));
      trendBody.innerHTML = trendMarkup(data.registrationTrend || [], range);
    });
  });
  container.querySelectorAll('[data-open-page]').forEach((button) => {
    button.addEventListener('click', () => ctx.navigate(button.getAttribute('data-open-page')));
  });
}
