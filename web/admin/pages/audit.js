import { apiGet } from '../api.js';
import {
  AUDIT_ACTIONS, auditDescription, auditMeta, badge, emptyRow, errorBanner, escapeHtml, formatDate, formatNumber, formatTime,
  icon, renderPagination, selectHtml, shortId,
} from '../ui.js';

export const title = '审计日志';

const PAGE_SIZE = 20;
const state = { page: 1, q: '', category: 'all' };
const CATEGORY_LABELS = { account: '账户', system: '系统', other: '其他' };

function timeCell(epoch) {
  return '<div class="cell-main">' + escapeHtml(formatDate(epoch)) + '</div><div class="cell-sub">' + escapeHtml(formatTime(epoch)) + '</div>';
}

function targetCell(entry) {
  if (!entry.targetId) return '<span class="muted">—</span>';
  return '<span class="mono" title="' + escapeHtml(entry.targetId) + '">' + escapeHtml(shortId(entry.targetId)) + '</span>';
}

function detailCell(entry) {
  const description = auditDescription(entry);
  return '<div class="cell-sub">' + escapeHtml(description) + '</div>';
}

export async function render(container, ctx) {
  const all = await apiGet('/api/admin/audit', { page: 1, pageSize: 1 }, ctx.signal);

  container.innerHTML =
    '<div class="page-head"><div><h1>审计日志</h1><p>记录管理台内的关键操作；来源 IP 由服务端脱敏。</p></div>' +
    '<div class="page-actions"><button class="btn btn-primary" type="button" data-refresh-audit>' + icon('refresh', 16) + '刷新</button></div></div>' +
    '<div class="mini-stats">' +
      '<div class="card mini-stat"><div class="mini-label">全部记录</div><div class="mini-value" id="auditAllCount">' + formatNumber(all.total) + '</div><div class="mini-hint">管理台关键操作</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">当前结果</div><div class="mini-value gold" id="auditCurrentCount">—</div><div class="mini-hint">匹配当前筛选条件</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">已记录动作</div><div class="mini-value green">' + formatNumber(Object.keys(AUDIT_ACTIONS).length) + '</div><div class="mini-hint">登录/退出、查看详情、撤销会话</div></div>' +
    '</div>' +
    '<div class="filter-bar">' +
      '<div class="field">' + icon('search', 16) + '<input class="input" id="auditSearch" type="search" placeholder="搜索操作、对象、操作人或原因" aria-label="搜索审计日志" autocomplete="off" value="' + escapeHtml(state.q) + '"></div>' +
      selectHtml('auditCategory', '操作分类筛选', [['all', '全部分类'], ['account', '账户'], ['system', '系统']], state.category) +
      '<button class="btn btn-ghost btn-sm" type="button" data-reset-audit>重置</button>' +
      '<div class="filter-meta" id="auditCount"></div>' +
    '</div>' +
    '<div id="auditError"></div>' +
    '<section class="card table-card">' +
      '<div class="table-hint">' + icon('arrowRight', 13) + '左右滑动查看完整字段</div>' +
      '<div class="table-scroll"><table class="data-table" aria-label="审计日志列表"><thead><tr><th>时间</th><th>操作人</th><th>操作</th><th>分类</th><th>对象</th><th>详情</th><th>来源 IP</th></tr></thead><tbody id="auditTableBody"></tbody></table></div>' +
      '<div id="auditPagination"></div>' +
    '</section>';

  const tbody = container.querySelector('#auditTableBody');
  const paginationEl = container.querySelector('#auditPagination');
  const countEl = container.querySelector('#auditCount');
  const errorEl = container.querySelector('#auditError');
  const currentCountEl = container.querySelector('#auditCurrentCount');
  let listController = null;
  let searchTimer = null;
  ctx.signal.addEventListener('abort', () => {
    if (listController) listController.abort();
    if (searchTimer) window.clearTimeout(searchTimer);
  }, { once: true });

  function showListError(message) {
    errorEl.innerHTML = errorBanner(message);
    tbody.innerHTML = emptyRow(7, '加载失败', '请检查网络后重试。');
    paginationEl.innerHTML = '';
    countEl.textContent = '';
  }

  async function loadList() {
    if (ctx.signal.aborted) return;
    if (listController) listController.abort();
    listController = new AbortController();
    errorEl.innerHTML = '';
    try {
      const data = await apiGet('/api/admin/audit', {
        page: state.page, pageSize: PAGE_SIZE, q: state.q, category: state.category,
      }, listController.signal);
      state.page = data.page;
      currentCountEl.textContent = formatNumber(data.total);
      countEl.textContent = '共 ' + formatNumber(data.total) + ' 条日志';
      if (!data.items || data.items.length === 0) {
        tbody.innerHTML = emptyRow(7, '没有找到匹配的审计记录', '试试调整搜索词或筛选条件。');
      } else {
        tbody.innerHTML = data.items.map((entry) => {
          const meta = auditMeta(entry.action);
          return '<tr>' +
            '<td>' + timeCell(entry.createdAt) + '</td>' +
            '<td><div class="user-cell"><div><div class="user-name">' + escapeHtml(entry.actorUsername || '管理员') + '</div><div class="user-handle">管理员</div></div></div></td>' +
            '<td>' + badge(meta.label, meta.tone === 'muted' ? 'muted' : meta.tone, false) + '</td>' +
            '<td>' + escapeHtml(CATEGORY_LABELS[meta.category] || CATEGORY_LABELS.other) + '</td>' +
            '<td>' + targetCell(entry) + '</td>' +
            '<td>' + detailCell(entry) + '</td>' +
            '<td class="mono">' + escapeHtml(entry.sourceIpMasked || '—') + '</td>' +
            '</tr>';
        }).join('');
      }
      paginationEl.innerHTML = renderPagination({
        page: data.page, totalPages: data.totalPages, total: data.total, pageSize: data.pageSize, unit: '条日志',
      });
    } catch (error) {
      if (error && error.name === 'AbortError') return;
      if (error && (error.status === 401 || error.status === 403)) return;
      showListError(error && error.message ? error.message : '加载审计日志失败');
    }
  }

  function resetFilters() {
    state.page = 1;
    state.q = '';
    state.category = 'all';
    container.querySelector('#auditSearch').value = '';
    container.querySelector('#auditCategory').value = 'all';
    loadList();
  }

  container.addEventListener('click', (event) => {
    if (event.target.closest('[data-retry]')) {
      loadList();
      return;
    }
    if (event.target.closest('[data-refresh-audit]')) {
      loadList();
      return;
    }
    if (event.target.closest('[data-reset-audit]')) {
      resetFilters();
      return;
    }
    const pageButton = event.target.closest('#auditPagination [data-page-nav]');
    if (pageButton) {
      if (pageButton.disabled) return;
      state.page += pageButton.getAttribute('data-page-nav') === 'next' ? 1 : -1;
      loadList();
    }
  }, { signal: ctx.signal });

  container.addEventListener('change', (event) => {
    if (event.target.id === 'auditCategory') {
      state.category = event.target.value;
      state.page = 1;
      loadList();
    }
  }, { signal: ctx.signal });

  const searchInput = container.querySelector('#auditSearch');
  searchInput.addEventListener('input', () => {
    window.clearTimeout(searchTimer);
    searchTimer = window.setTimeout(() => {
      if (ctx.signal.aborted) return;
      state.q = searchInput.value.trim();
      state.page = 1;
      loadList();
    }, 250);
  }, { signal: ctx.signal });

  await loadList();
}
