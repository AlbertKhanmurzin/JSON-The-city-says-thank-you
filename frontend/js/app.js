import { api, fetchDemoUsers, getDemoUser, isUnauthorized, setDemoUser } from './api.js';
import {
  escapeHtml,
  initials,
  installImageFallbacks,
  roleLabel,
} from './helpers.js';
import { icon, toast } from './ui.js';
import { renderCatalog, renderCatalogDetail } from './views/catalog.js';
import { renderRewards } from './views/rewards.js';
import { renderAccount } from './views/account.js';
import {
  renderOrganizerDetail,
  renderOrganizerForm,
  renderOrganizerList,
} from './views/organizer.js';
import { renderAudit, renderModerationDetail, renderModerationList } from './views/moderation.js';

const state = {
  me: null,
  demoUsers: [],
  renderSeq: 0,
};

function parseRoute() {
  const raw = window.location.hash.replace(/^#\/?/, '');
  const [path] = raw.split('?');
  return path.split('/').filter(Boolean).map((segment) => decodeURIComponent(segment));
}

function homeRouteFor(me) {
  if (me?.role === 'ORGANIZER') {
    return '#/organizer';
  }
  if (me?.role === 'MODERATOR') {
    return '#/moderation';
  }
  return '#/catalog';
}

function activeNavKey() {
  const segments = parseRoute();
  if (segments[0] === 'organizer' && segments[1] === 'new') {
    return 'organizer-new';
  }
  if (segments[0] === 'organizer' && segments[2] === 'edit') {
    return 'organizer';
  }
  return segments[0] ?? '';
}

function renderNav() {
  const nav = document.querySelector('[data-app-nav]');
  if (!nav || !state.me) {
    return;
  }
  const permissions = new Set(state.me.permissions ?? []);
  const items = [];
  if (permissions.has('CATALOG_VIEW')) {
    items.push({ href: '#/catalog', label: 'Мероприятия', icon: 'calendar', key: 'catalog' });
  }
  if (permissions.has('REWARD_REDEEM')) {
    items.push({ href: '#/rewards', label: 'Награды', icon: 'gift', key: 'rewards' });
  }
  if (permissions.has('EVENT_PARTICIPATE')) {
    items.push({ href: '#/me', label: 'Мой кабинет', icon: 'coins', key: 'me' });
  }
  if (permissions.has('EVENT_VIEW_OWN')) {
    items.push({ href: '#/organizer', label: 'Мои мероприятия', icon: 'clipboard', key: 'organizer' });
  }
  if (permissions.has('EVENT_CREATE')) {
    items.push({ href: '#/organizer/new', label: 'Создать', icon: 'plus', key: 'organizer-new' });
  }
  if (permissions.has('MODERATION_VIEW_ALL')) {
    items.push({ href: '#/moderation', label: 'Модерация', icon: 'shield', key: 'moderation' });
  }
  if (permissions.has('AUDIT_VIEW')) {
    items.push({ href: '#/audit', label: 'Аудит', icon: 'clipboard', key: 'audit' });
  }

  const active = activeNavKey();
  nav.innerHTML = items.map((item) => {
    const isActive = item.key === active;
    return `<a href="${item.href}" class="${isActive ? 'is-active' : ''}">${icon(item.icon, 18)} ${escapeHtml(item.label)}</a>`;
  }).join('');
}

function renderUserSwitcher() {
  const root = document.querySelector('[data-user-switcher]');
  if (!root || !state.me) {
    return;
  }
  root.innerHTML = `
    <button class="user-chip" type="button" data-user-toggle aria-expanded="false" aria-haspopup="menu">
      <span class="user-chip__avatar">${escapeHtml(initials(state.me.displayName))}</span>
      <span class="user-chip__info">
        <span class="user-chip__name">${escapeHtml(state.me.displayName)}</span>
        <span class="user-chip__role">${escapeHtml(roleLabel(state.me.role))}</span>
      </span>
    </button>
    <div class="user-menu" data-user-menu hidden>
      <div class="user-menu__title">Демо-пользователь</div>
      ${state.demoUsers.map((user) => `
        <button class="user-option ${user.login === state.me.login ? 'is-active' : ''}" type="button" data-demo-user="${escapeHtml(user.login)}">
          <span class="user-option__avatar">${escapeHtml(initials(user.displayName))}</span>
          <span>
            <span class="user-option__name">${escapeHtml(user.displayName)}</span>
            <span class="user-option__meta">@${escapeHtml(user.login)} · ${escapeHtml(roleLabel(user.role))}</span>
          </span>
        </button>
      `).join('')}
    </div>
  `;
}

function renderShell() {
  renderNav();
  renderUserSwitcher();
}

async function refreshMe() {
  try {
    state.me = await api('/auth/me');
  } catch (error) {
    if (isUnauthorized(error)) {
      setDemoUser('resident');
      state.me = await api('/auth/me');
    } else {
      throw error;
    }
  }
  renderShell();
  return state.me;
}

function showFatalError(error) {
  const view = document.querySelector('[data-view]');
  if (!view) {
    return;
  }
  view.innerHTML = `
    <div class="access-note" style="margin-top:24px">
      <h2>Сервис временно недоступен</h2>
      <p>${escapeHtml(error?.message || 'Не удалось подключиться к backend.')}</p>
      <p class="small">Запустите backend командой <code>./gradlew bootRun --args='--spring.profiles.active=demo'</code> из папки <code>backend/</code> и обновите страницу.</p>
      <button class="btn btn--accent" type="button" onclick="window.location.reload()">Повторить</button>
    </div>
  `;
}

function setTitle(title) {
  document.title = `${title} — Город говорит спасибо`;
}

async function renderRoute() {
  const seq = ++state.renderSeq;
  const segments = parseRoute();
  const ctx = {
    me: state.me,
    demoUsers: state.demoUsers,
    refreshMe,
    setView(html) {
      const view = document.querySelector('[data-view]');
      if (view) {
        view.innerHTML = html;
        installImageFallbacks(view);
      }
    },
  };

  if (segments.length === 0) {
    const target = homeRouteFor(state.me);
    window.history.replaceState(null, '', target);
    return renderRoute();
  }

  const [section, second, third] = segments;
  const view = document.querySelector('[data-view]');
  if (view) {
    view.innerHTML = '<div class="spinner" aria-label="Загрузка"></div>';
  }

  try {
    if (section === 'catalog' && !second) {
      setTitle('Мероприятия');
      await renderCatalog(ctx);
    } else if (section === 'catalog' && second) {
      setTitle('Мероприятие');
      await renderCatalogDetail(ctx, second);
    } else if (section === 'rewards') {
      setTitle('Награды');
      await renderRewards(ctx);
    } else if (section === 'me') {
      setTitle('Мой кабинет');
      await renderAccount(ctx);
    } else if (section === 'organizer' && !second) {
      setTitle('Мои мероприятия');
      await renderOrganizerList(ctx);
    } else if (section === 'organizer' && second === 'new') {
      setTitle('Новое мероприятие');
      await renderOrganizerForm(ctx, null);
    } else if (section === 'organizer' && second && third === 'edit') {
      setTitle('Редактирование мероприятия');
      await renderOrganizerForm(ctx, second);
    } else if (section === 'organizer' && second) {
      setTitle('Мероприятие организатора');
      await renderOrganizerDetail(ctx, second);
    } else if (section === 'moderation' && !second) {
      setTitle('Модерация');
      await renderModerationList(ctx);
    } else if (section === 'moderation' && second) {
      setTitle('Карточка модерации');
      await renderModerationDetail(ctx, second);
    } else if (section === 'audit') {
      setTitle('Журнал аудита');
      await renderAudit(ctx);
    } else {
      setTitle('Страница не найдена');
      view.innerHTML = `
        <div class="access-note" style="margin-top:24px">
          <h2>Страница не найдена</h2>
          <p>Такой страницы в сервисе нет. Вернитесь к мероприятиям или в личный кабинет.</p>
          <a class="btn btn--accent" href="${homeRouteFor(state.me)}">На главную сервиса</a>
        </div>
      `;
    }
  } catch (error) {
    if (isUnauthorized(error)) {
      setDemoUser('resident');
      toast('Демо-пользователь не найден, включён житель Айгуль', 'warning');
      await refreshMe();
      if (seq === state.renderSeq) {
        await renderRoute();
      }
      return;
    }
    if (seq !== state.renderSeq) {
      return;
    }
    showFatalError(error);
    return;
  }

  if (seq !== state.renderSeq) {
    return;
  }
  renderNav();
  installImageFallbacks(document);
}

async function bootstrap() {
  const view = document.querySelector('[data-view]');
  try {
    state.demoUsers = await fetchDemoUsers();
    state.me = await api('/auth/me');
  } catch (error) {
    if (isUnauthorized(error)) {
      setDemoUser('resident');
      try {
        state.demoUsers = await fetchDemoUsers();
        state.me = await api('/auth/me');
      } catch (retryError) {
        showFatalError(retryError);
        return;
      }
    } else {
      showFatalError(error);
      return;
    }
  }

  renderShell();
  await renderRoute();
  if (view && view.querySelector('.spinner')) {
    view.innerHTML = '';
  }
}

document.addEventListener('click', async (event) => {
  const toggle = event.target.closest('[data-user-toggle]');
  if (toggle) {
    const menu = document.querySelector('[data-user-menu]');
    if (menu) {
      menu.hidden = !menu.hidden;
      toggle.setAttribute('aria-expanded', String(!menu.hidden));
    }
    return;
  }

  const option = event.target.closest('[data-demo-user]');
  if (option) {
    const login = option.dataset.demoUser;
    if (login && login !== getDemoUser()) {
      setDemoUser(login);
      try {
        await refreshMe();
        toast(`Вы вошли как ${state.me.displayName}`, 'success');
        const target = homeRouteFor(state.me);
        if (window.location.hash === target) {
          await renderRoute();
        } else {
          window.location.hash = target;
        }
      } catch (error) {
        toast(error.message, 'error');
      }
    }
    document.querySelector('[data-user-menu]')?.setAttribute('hidden', '');
    return;
  }

  if (!event.target.closest('[data-user-menu]') && !event.target.closest('[data-user-toggle]')) {
    const menu = document.querySelector('[data-user-menu]');
    if (menu && !menu.hidden) {
      menu.hidden = true;
      document.querySelector('[data-user-toggle]')?.setAttribute('aria-expanded', 'false');
    }
  }
});

window.addEventListener('hashchange', () => {
  renderRoute();
});

bootstrap();
