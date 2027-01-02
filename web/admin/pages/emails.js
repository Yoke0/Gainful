import { apiGet } from '../api.js';
import {
  badge, emptyRow, errorBanner, escapeHtml, formatDateTime, formatNumber, icon, renderPagination, selectHtml,
} from '../ui.js';

export const title = '邮件队列';

const PAGE_SIZE = 20;
const state = { page: 1, q: '', status: 'all' };
const TEMPLATE_LABELS = {
  REGISTER: '注册验证',
  EMAIL_CHANGE_OLD: '更换邮箱 · 旧地址确认',
  EMAIL_CHANGE_NEW: '更换邮箱 · 新地址确认',
  VERIFY_EMAIL: '验证邮箱',
  RESET_PASSWORD: '重置密码',
  EMAIL_CHANGED_NOTICE: '邮箱已更换通知',
  PASSWORD_CHANGED_NOTICE: '密码已修改通知',
  PASSWORD_RESET_NOTICE: '密码已重置通知',
};

function templateLabel(template) {
  return TEMPLATE_LABELS[template] || template;
}

function statusBadge(status) {
  if (status === 'pending') return badge('待发送', 'gold');
  if (status === 'sent') return badge('已发送', 'green');
  if (status === 'failed') return badge('投递失败', 'red');
  return badge(status, 'muted');
}

export async function render(container, ctx) {
  const overview = await apiGet('/api/admin/overview', null, ctx.signal);
  const counts = overview.counts;

  container.innerHTML =
    '<div class="page-head"><div><h1>邮件队列</h1><p>只读视图；Outbox Worker 会自动重试临时失败，首版不提供手动重试。</p></div>' +
    '<div class="page-actions"><button class="btn btn-primary" type="button" data-refresh-emails>' + icon('refresh', 16) + '刷新</button></div></div>' +
    '<div class="mini-stats">' +
      '<div class="card mini-stat"><div class="mini-label">待发送</div><div class="mini-value gold">' + formatNumber(counts.pendingEmails) + '</div><div class="mini-hint">等待 Outbox Worker 领取</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">投递失败</div><div class="mini-value red">' + formatNumber(counts.failedEmails) + '</div><div class="mini-hint">达到最大尝试次数</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">已发送</div><div class="mini-value green" id="sentEmailCount">—</div><div class="mini-hint">队列中保留的发送记录</div></div>' +
    '</div>' +
    '<div class="filter-bar">' +
      '<div class="field">' + icon('search', 16) + '<input class="input" id="emailsSearch" type="search" placeholder="搜索邮件 ID 或模板键" aria-label="搜索邮件队列" autocomplete="off" value="' + escapeHtml(state.q) + '"></div>' +
      selectHtml('emailsStatus', '投递状态筛选', [['all', '全部状态'], ['pending', '待发送'], ['sent', '已发送'], ['failed', '失败']], state.status) +
      '<button class="btn btn-ghost btn-sm" type="button" data-reset-emails>重置</button>' +
      '<div class="filter-meta" id="emailsCount"></div>' +
    '</div>' +
    '<div id="emailsError"></div>' +
    '<section class="card table-card">' +
      '<div class="table-hint">' + icon('arrowRight', 13) + '左右滑动查看完整字段</div>' +
      '<div class="table-scroll"><table class="data-table" aria-label="邮件队列列表"><thead><tr><th>收件人</th><th>模板</th><th>状态</th><th class="align-right">尝试</th><th>创建时间</th><th>最后错误</th></tr></thead><tbody id="emailsTableBody"></tbody></table></div>' +
      '<div id="emailsPagination"></div>' +
    '</section>';

  const tbody = container.querySelector('#emailsTableBody');
  const paginationEl = container.querySelector('#emailsPagination');
  const countEl = container.querySelector('#emailsCount');
  const errorEl = container.querySelector('#emailsError');
  const sentCountEl = container.querySelector('#sentEmailCount');
  let listController = null;
  let searchTimer = null;
  ctx.signal.addEventListener('abort', () => {
    if (listController) listController.abort();
    if (searchTimer) window.clearTimeout(searchTimer);
  }, { once: true });

  async function loadSentCount() {
    try {
      const sent = await apiGet('/api/admin/email-outbox', { status: 'sent', page: 1, pageSize: 1 }, ctx.signal);
      sentCountEl.textContent = formatNumber(sent.total);
    } catch (error) {
      if (error && (error.name === 'AbortError' || error.status === 401 || error.status === 403)) return;
      sentCountEl.textContent = '—';
    }
  }
  loadSentCount();

  function showListError(message) {
    errorEl.innerHTML = errorBanner(message);
    tbody.innerHTML = emptyRow(6, '加载失败', '请检查网络后重试。');
    paginationEl.innerHTML = '';
    countEl.textContent = '';
  }

  async function loadList() {
    if (ctx.signal.aborted) return;
    if (listController) listController.abort();
    listController = new AbortController();
    errorEl.innerHTML = '';
    try {
      const data = await apiGet('/api/admin/email-outbox', {
        page: state.page, pageSize: PAGE_SIZE, q: state.q, status: state.status,
      }, listController.signal);
      state.page = data.page;
      renderRows(data);
    } catch (error) {
      if (error && error.name === 'AbortError') return;
      if (error && (error.status === 401 || error.status === 403)) return;
      showListError(error && error.message ? error.message : '加载邮件队列失败');
    }
  }

  function renderRows(data) {
    countEl.textContent = '共 ' + formatNumber(data.total) + ' 封邮件';
    if (!data.items || data.items.length === 0) {
      tbody.innerHTML = emptyRow(6, '没有找到匹配的邮件', '试试调整搜索词或筛选条件。');
    } else {
      tbody.innerHTML = data.items.map((email) => {
        const errorText = email.lastError
          ? '<span title="' + escapeHtml(email.lastError) + '">' + escapeHtml(email.lastError) + '</span>'
          : '<span class="muted">—</span>';
        return '<tr>' +
          '<td><div class="cell-main mono" title="收件人已脱敏">' + escapeHtml(email.toEmailMasked) + '</div><div class="cell-sub mono">' + escapeHtml(email.id) + '</div></td>' +
          '<td><div class="cell-main">' + escapeHtml(templateLabel(email.template)) + '</div><div class="cell-sub mono">' + escapeHtml(email.template) + '</div></td>' +
          '<td>' + statusBadge(email.status) + '</td>' +
          '<td class="align-right mono">' + formatNumber(email.attempts) + '</td>' +
          '<td>' + escapeHtml(formatDateTime(email.createdAt)) + '</td>' +
          '<td><div class="cell-sub">' + errorText + '</div></td>' +
          '</tr>';
      }).join('');
    }
    paginationEl.innerHTML = renderPagination({
      page: data.page, totalPages: data.totalPages, total: data.total, pageSize: data.pageSize, unit: '封邮件',
    });
  }

  function resetFilters() {
    state.page = 1;
    state.q = '';
    state.status = 'all';
    container.querySelector('#emailsSearch').value = '';
    container.querySelector('#emailsStatus').value = 'all';
    loadList();
  }

  container.addEventListener('click', (event) => {
    if (event.target.closest('[data-retry]')) {
      loadList();
      return;
    }
    if (event.target.closest('[data-refresh-emails]')) {
      loadSentCount();
      loadList();
      return;
    }
    if (event.target.closest('[data-reset-emails]')) {
      resetFilters();
      return;
    }
    const pageButton = event.target.closest('#emailsPagination [data-page-nav]');
    if (pageButton) {
      if (pageButton.disabled) return;
      state.page += pageButton.getAttribute('data-page-nav') === 'next' ? 1 : -1;
      loadList();
    }
  }, { signal: ctx.signal });

  container.addEventListener('change', (event) => {
    if (event.target.id === 'emailsStatus') {
      state.status = event.target.value;
      state.page = 1;
      loadList();
    }
  }, { signal: ctx.signal });

  const searchInput = container.querySelector('#emailsSearch');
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
