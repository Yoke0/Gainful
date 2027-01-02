import { fetchMe, login, logout, apiGet } from './api.js';
import { closeDrawer, closeModal, escapeHtml, hydrateIcons, icon, initials, loadingCard } from './ui.js';
import * as overview from './pages/overview.js';
import * as users from './pages/users.js';
import * as sessions from './pages/sessions.js';
import * as transactions from './pages/transactions.js';
import * as admins from './pages/admins.js';
import * as emails from './pages/emails.js';
import * as audit from './pages/audit.js';
import * as system from './pages/system.js';

const PAGES = {
  overview: overview,
  users: users,
  sessions: sessions,
  transactions: transactions,
  admins: admins,
  emails: emails,
  audit: audit,
  system: system,
};

const app = document.getElementById('app');
const loginScreen = document.getElementById('loginScreen');
const loginForm = document.getElementById('loginForm');
const loginError = document.getElementById('loginError');
const loginSubmit = document.getElementById('loginSubmit');
const loginUsername = document.getElementById('loginUsername');
const loginPassword = document.getElementById('loginPassword');
const pageContent = document.getElementById('pageContent');
const loadingBar = document.getElementById('loadingBar');
const refreshBtn = document.getElementById('refreshBtn');
const mobileMenuBtn = document.getElementById('mobileMenuBtn');
const collapseBtn = document.getElementById('collapseBtn');
const sidebarScrim = document.getElementById('sidebarScrim');
const logoutBtn = document.getElementById('logoutBtn');
const serviceChip = document.getElementById('serviceChip');
const serviceText = document.getElementById('serviceText');
const updatedAt = document.getElementById('updatedAt');

let currentPage = null;
let pageAbort = null;
let chromeAbort = null;

function setupStatic() {
  hydrateIcons(document);
  mobileMenuBtn.innerHTML = icon('menu', 18);
  collapseBtn.innerHTML = icon('collapse', 16);
  logoutBtn.innerHTML = icon('logout', 17);
  refreshBtn.innerHTML = icon('refresh', 17);
}

function setLoginError(message) {
  if (!message) {
    loginError.textContent = '';
    loginError.classList.add('hidden');
  } else {
    loginError.textContent = message;
    loginError.classList.remove('hidden');
  }
}

function showLogin(message) {
  closeDrawer();
  closeModal();
  if (pageAbort) pageAbort.abort();
  if (chromeAbort) chromeAbort.abort();
  pageAbort = null;
  chromeAbort = null;
  currentPage = null;
  app.classList.add('hidden');
  loginScreen.classList.remove('hidden');
  setLoginError(message || '');
  loginSubmit.disabled = false;
  loginSubmit.textContent = '进入管理台';
  loginPassword.value = '';
  loginForm.reset();
  if (loginScreen.scrollTo) loginScreen.scrollTo(0, 0);
  window.scrollTo(0, 0);
  loginUsername.focus();
}

function showApp(me) {
  loginScreen.classList.add('hidden');
  app.classList.remove('hidden');
  document.getElementById('profileName').textContent = me.nickname || me.username;
  document.getElementById('profileInitial').textContent = initials(me.nickname || me.username);
  document.getElementById('profileName').title = me.username + ' · ' + me.emailMasked;
  const requested = (window.location.hash || '').replace('#', '');
  navigate(PAGES[requested] ? requested : 'overview');
}

function setMobileNav(open) {
  app.classList.toggle('mobile-nav-open', open);
  mobileMenuBtn.setAttribute('aria-expanded', String(open));
}

function setService(ok) {
  serviceChip.classList.toggle('unavailable', !ok);
  serviceText.textContent = ok ? '服务正常' : '服务连接异常';
}

function setUpdatedStamp() {
  const now = new Date();
  const value = [now.getHours(), now.getMinutes(), now.getSeconds()].map((part) => String(part).padStart(2, '0')).join(':');
  updatedAt.textContent = value;
}

function updateNav(page) {
  document.querySelectorAll('.nav-item[data-page]').forEach((item) => {
    const active = item.getAttribute('data-page') === page;
    item.classList.toggle('active', active);
    if (active) item.setAttribute('aria-current', 'page');
    else item.removeAttribute('aria-current');
  });
  document.getElementById('crumbCurrent').textContent = PAGES[page] ? PAGES[page].title : '管理台';
}

async function refreshChromeData() {
  if (chromeAbort) chromeAbort.abort();
  chromeAbort = new AbortController();
  try {
    const data = await apiGet('/api/admin/overview', null, chromeAbort.signal);
    const pending = Number(data.counts.pendingEmails) + Number(data.counts.failedEmails);
    const badge = document.getElementById('navEmailBadge');
    badge.textContent = String(pending);
    badge.classList.toggle('hidden', pending === 0);
    setService(true);
  } catch (error) {
    if (error && error.name === 'AbortError') return;
    if (error && (error.status === 401 || error.status === 403)) return;
    setService(false);
  }
}

async function navigate(page, options) {
  const opts = options || {};
  if (!PAGES[page]) page = 'overview';
  if (currentPage === page && opts.force === false) return;
  closeDrawer();
  closeModal();
  if (pageAbort) pageAbort.abort();
  pageAbort = new AbortController();
  pageAbort.signal.addEventListener('abort', () => {
    loadingBar.classList.remove('active');
  });
  currentPage = page;
  updateNav(page);
  setMobileNav(false);
  if (!opts.keepHash) {
    try {
      window.history.replaceState(null, '', '#' + page);
    } catch (error) {
      // file:// previews may reject history updates.
    }
  }
  pageContent.setAttribute('aria-busy', 'true');
  pageContent.innerHTML = loadingCard(5);
  loadingBar.classList.add('active');
  try {
    await PAGES[page].render(pageContent, {
      signal: pageAbort.signal,
      navigate: navigate,
      refresh: () => navigate(currentPage, { keepHash: true }),
    });
    if (pageAbort.signal.aborted) return;
    pageContent.setAttribute('aria-busy', 'false');
    loadingBar.classList.remove('active');
    setUpdatedStamp();
    refreshChromeData();
  } catch (error) {
    if (error && error.name === 'AbortError') return;
    pageContent.setAttribute('aria-busy', 'false');
    loadingBar.classList.remove('active');
    if (error && (error.status === 401 || error.status === 403)) return;
    pageContent.innerHTML = '<div class="page-head"><div><h1>' + PAGES[page].title + '</h1></div></div>' +
      '<div class="error-banner" role="alert"><span>' + escapeHtml(error && error.message ? error.message : '加载失败，请稍后重试') +
      '</span><button class="btn btn-secondary btn-sm" type="button" data-route-retry>重试</button></div>';
    setService(false);
  }
}

loginForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  const username = loginUsername.value.trim();
  const password = loginPassword.value;
  if (!username || !password) {
    setLoginError('请输入用户名或邮箱与密码');
    return;
  }
  setLoginError('');
  loginSubmit.disabled = true;
  loginSubmit.textContent = '正在验证…';
  try {
    const me = await login(username, password);
    loginPassword.value = '';
    showApp(me);
  } catch (error) {
    if (error && error.status === 429 && error.retryAfter) {
      setLoginError('尝试次数过多，请在 ' + error.retryAfter + ' 秒后重试');
    } else if (error && error.status === 0) {
      setLoginError(error.message);
    } else {
      setLoginError(error && error.message ? error.message : '登录失败，请稍后重试');
    }
  } finally {
    loginSubmit.disabled = false;
    loginSubmit.textContent = '进入管理台';
  }
});

logoutBtn.addEventListener('click', async () => {
  logoutBtn.disabled = true;
  await logout();
  logoutBtn.disabled = false;
  showLogin('');
});

refreshBtn.addEventListener('click', async () => {
  if (!currentPage) return;
  refreshBtn.disabled = true;
  try {
    await navigate(currentPage, { keepHash: true });
  } finally {
    refreshBtn.disabled = false;
  }
});

document.addEventListener('click', (event) => {
  const navItem = event.target.closest('.nav-item[data-page]');
  if (navItem) {
    navigate(navItem.getAttribute('data-page'));
    return;
  }
  if (event.target.closest('[data-route-retry]')) {
    if (currentPage) navigate(currentPage, { keepHash: true });
  }
});

mobileMenuBtn.addEventListener('click', () => {
  const open = !app.classList.contains('mobile-nav-open');
  setMobileNav(open);
});
sidebarScrim.addEventListener('click', () => setMobileNav(false));
collapseBtn.addEventListener('click', () => {
  const collapsed = app.classList.toggle('sidebar-collapsed');
  collapseBtn.setAttribute('aria-expanded', String(!collapsed));
  collapseBtn.setAttribute('aria-label', collapsed ? '展开侧边栏' : '收起侧边栏');
  collapseBtn.title = collapsed ? '展开侧边栏' : '收起侧边栏';
});

window.addEventListener('admin:unauthorized', () => {
  showLogin('登录已过期，请重新登录');
});
window.addEventListener('admin:forbidden', () => {
  showLogin('当前账号没有管理员权限或权限已失效');
});
window.addEventListener('admin:data-changed', () => {
  refreshChromeData();
});
window.addEventListener('hashchange', () => {
  const page = (window.location.hash || '').replace('#', '');
  if (PAGES[page] && page !== currentPage) navigate(page, { updateHash: false, keepHash: true });
});

async function boot() {
  setupStatic();
  try {
    const me = await fetchMe();
    showApp(me);
  } catch (error) {
    if (error && error.status === 403) showLogin('当前账号没有管理员权限');
    else showLogin('');
  }
}

boot();
