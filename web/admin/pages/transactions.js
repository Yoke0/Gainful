import { apiGet } from '../api.js';
import { emptyRow, escapeHtml, formatNumber, icon } from '../ui.js';

export const title = '交易数据';

const TYPE_LABELS = { 0: '买入', 1: '卖出', 2: '分红' };
const TYPE_CLASSES = { 0: 'buy', 1: 'sell', 2: 'dividend' };

function shareBar(percent) {
  return '<div class="share-wrap"><progress class="share-progress" value="' + Math.max(0, Math.min(100, percent)).toFixed(1) + '" max="100" aria-label="占比"></progress><span class="share-value">' + percent.toFixed(1) + '%</span></div>';
}

export async function render(container, ctx) {
  const data = await apiGet('/api/admin/transactions/summary', null, ctx.signal);
  const activeTotal = Number(data.activeCount) || 0;

  let assetRows = '';
  (data.topAssets || []).forEach((asset) => {
    const share = activeTotal > 0 ? (asset.count / activeTotal) * 100 : 0;
    assetRows += '<tr><td><div class="cell-main">' + escapeHtml(asset.assetName || asset.assetCode) + '</div><div class="cell-sub mono">' + escapeHtml(asset.assetCode) + '</div></td>' +
      '<td class="align-right mono">' + formatNumber(asset.count) + '</td><td>' + shareBar(share) + '</td></tr>';
  });
  if (!assetRows) assetRows = emptyRow(3, '暂无有效交易', '用户录入交易后会在这里显示聚合统计。');

  let typeRows = '';
  (data.typeDistribution || []).forEach((item) => {
    const share = activeTotal > 0 ? (item.count / activeTotal) * 100 : 0;
    const label = TYPE_LABELS[item.type] || ('类型 ' + item.type);
    typeRows += '<div class="dist-row"><div class="dist-label"><span class="legend-dot ' + (TYPE_CLASSES[item.type] || 'other') + '"></span>' + escapeHtml(label) + '</div>' +
      '<div class="dist-track"><progress class="dist-progress" value="' + Math.max(0, Math.min(100, share)).toFixed(1) + '" max="100"></progress></div>' +
      '<div class="dist-count">' + formatNumber(item.count) + ' · ' + share.toFixed(1) + '%</div></div>';
  });

  container.innerHTML =
    '<div class="page-head"><div><h1>交易数据</h1><p>首版仅展示聚合统计；用户级交易明细查询不在当前范围。</p></div>' +
    '<div class="page-actions"><button class="btn btn-primary" type="button" data-reload-transactions>' + icon('refresh', 16) + '刷新</button></div></div>' +
    '<div class="mini-stats">' +
      '<div class="card mini-stat"><div class="mini-label">有效交易</div><div class="mini-value green">' + formatNumber(data.activeCount) + '</div><div class="mini-hint">已删除 ' + formatNumber(data.deletedCount) + ' 笔保留同步墓碑</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">今日新增</div><div class="mini-value gold">' + formatNumber(data.todayCount) + '</div><div class="mini-hint">按交易日统计</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">覆盖资产</div><div class="mini-value">' + formatNumber(data.assetCount) + '</div><div class="mini-hint">当前有效交易涉及的资产数</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">已删除交易</div><div class="mini-value red">' + formatNumber(data.deletedCount) + '</div><div class="mini-hint">软删除，客户端通过同步游标感知</div></div>' +
    '</div>' +
    '<section class="card">' +
      '<div class="card-body"><div class="privacy-panel"><div class="privacy-panel-icon">' + icon('lock', 20) + '</div><div>' +
      '<h3>首版不提供交易明细</h3><p>用户身份、交易数量、价格、金额与时间不会加载到页面。当前只展示聚合笔数与占比；后续如需处理用户申诉，再按具体用户 ID 或交易 ID 受控查询，并记录原因和审计。</p>' +
      '</div></div></div>' +
    '</section>' +
    '<div class="two-col spaced-top">' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">按资产汇总</h3><p class="card-sub">按有效交易笔数排序 · 展示前 8 项</p></div><span class="pill">聚合视图</span></div>' +
        '<div class="table-scroll"><table class="data-table" aria-label="按资产汇总"><thead><tr><th>资产</th><th class="align-right">交易笔数</th><th>占比</th></tr></thead><tbody>' + assetRows + '</tbody></table></div></section>' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">按类型分布</h3><p class="card-sub">买入、卖出与分红的结构</p></div><span class="pill">不含金额</span></div>' +
        '<div class="card-body"><div class="dist-list">' + typeRows + '</div><div class="empty-inline">仅展示聚合笔数与占比，不包含金额、用户或交易 ID。</div></div></section>' +
    '</div>';

  const reload = () => ctx.refresh();
  container.addEventListener('click', (event) => {
    if (event.target.closest('[data-reload-transactions]')) reload();
  }, { signal: ctx.signal });
}
