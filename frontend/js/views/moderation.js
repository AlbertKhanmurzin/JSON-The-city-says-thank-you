import { api } from '../api.js';
import {
  escapeHtml,
  imageMarkup,
  formatDateRange,
  formatDateTime,
  formatNumber,
  pointsLabel,
  sourceLabel,
  typeLabel,
  verdictClass,
  verdictLabel,
} from '../helpers.js';
import {
  confirmDialog,
  emptyState,
  icon,
  loadingBlock,
  statCard,
  toast,
} from '../ui.js';

let moderationIncludeFinished = false;
let moderationGroup = 'ALL';
let moderationType = 'ALL';
let moderationRefreshTimer = null;
let moderationRefreshGeneration = 0;

const MODERATION_REFRESH_MS = 4000;

function stopModerationAutoRefresh() {
  if (moderationRefreshTimer !== null) {
    window.clearTimeout(moderationRefreshTimer);
    moderationRefreshTimer = null;
  }
}

function queueSignature(events) {
  return JSON.stringify(events.map((item) => ({
    id: item.id,
    version: item.currentVersion,
    seenVersion: item.moderatorSeenVersion,
    isNew: item.isNew,
    isChanged: item.isChanged,
    group: item.group,
    agentNoIssues: item.agentNoIssues,
    decisionId: item.activeDecision?.id ?? null,
    verdict: item.activeDecision?.verdict ?? null,
    source: item.activeDecision?.source ?? null,
    participations: item.participationsCount,
    registrations: item.registrationsCount,
  })));
}

// Новое мероприятие появляется в очереди после ответа агента, поэтому обновляем список сами.
function scheduleModerationAutoRefresh(ctx, events, generation) {
  stopModerationAutoRefresh();
  const signature = queueSignature(events);

  const poll = async () => {
    moderationRefreshTimer = null;
    if (generation !== moderationRefreshGeneration || window.location.hash !== '#/moderation') {
      return;
    }
    if (document.visibilityState === 'hidden') {
      moderationRefreshTimer = window.setTimeout(poll, MODERATION_REFRESH_MS);
      return;
    }

    let fresh;
    try {
      fresh = await api(`/moderation/events?group=ALL&includeFinished=${moderationIncludeFinished}`);
    } catch {
      if (generation === moderationRefreshGeneration) {
        moderationRefreshTimer = window.setTimeout(poll, MODERATION_REFRESH_MS);
      }
      return;
    }

    if (generation !== moderationRefreshGeneration || window.location.hash !== '#/moderation') {
      return;
    }
    const freshEvents = Array.isArray(fresh) ? fresh : [];
    if (queueSignature(freshEvents) !== signature) {
      renderModerationList(ctx);
      return;
    }
    moderationRefreshTimer = window.setTimeout(poll, MODERATION_REFRESH_MS);
  };

  moderationRefreshTimer = window.setTimeout(poll, MODERATION_REFRESH_MS);
}

function accessDenied() {
  return `
    <div class="access-note">
      <h2>Раздел доступен модераторам</h2>
      <p>Переключите демо-пользователя на аккаунт модератора, чтобы увидеть приоритетную очередь, ленту надзора и историю решений.</p>
    </div>
  `;
}

function groupLabel(group) {
  return group === 'PRIORITY' ? 'Приоритетная очередь' : 'Лента надзора';
}

function groupPill(group) {
  return group === 'PRIORITY'
    ? '<span class="pill pill--warning">Приоритет</span>'
    : '<span class="pill pill--accent">Надзор</span>';
}

function queueCard(item) {
  const decision = item.activeDecision;
  const history = Array.isArray(item.decisionHistory) ? item.decisionHistory : [];
  const agentDecision = [...history]
    .reverse()
    .find((entry) => entry.source === 'AGENT' && entry.eventVersion === item.currentVersion) ?? null;
  const version = item.currentVersionData ?? {};
  const riskCount = agentDecision?.riskFlags?.length ?? 0;
  const summary = agentDecision?.summary || decision?.summary;
  return `
    <a class="queue-card" href="#/moderation/${encodeURIComponent(item.id)}">
      <div class="queue-card__top">
        <div class="row" style="gap:6px">
          ${groupPill(item.group)}
          ${item.isNew ? '<span class="pill pill--danger">Новая заявка</span>' : ''}
          ${item.isChanged ? '<span class="pill pill--warning">Изменено</span>' : ''}
          ${item.agentNoIssues ? '<span class="pill pill--success">Нет вопросов</span>' : ''}
        </div>
        <span class="muted tiny">v${item.currentVersion}</span>
      </div>
      <h3>${escapeHtml(version.title || 'Мероприятие')}</h3>
      <div class="queue-card__meta">
        <span>${escapeHtml(typeLabel(version.verificationType))}</span>
        <span>${escapeHtml(formatDateRange(version.startsAt, version.endsAt))}</span>
        <span>организатор: ${escapeHtml(item.organizerId)}</span>
      </div>
      ${decision ? `
        <div class="queue-card__summary">
          <div class="row" style="gap:6px;margin-bottom:6px">
            <span class="${verdictClass(decision.verdict)}">${escapeHtml(verdictLabel(decision.verdict))}</span>
            <span class="pill">${escapeHtml(sourceLabel(decision.source))}</span>
            ${riskCount > 0 ? `<span class="pill pill--warning">${riskCount} ${riskCount === 1 ? 'риск' : 'риска'}</span>` : ''}
          </div>
          ${escapeHtml(summary || 'Резюме пока нет')}
        </div>
      ` : '<div class="queue-card__summary">Решение по текущей версии ещё не вынесено.</div>'}
      <div class="queue-card__footer">
        <span class="muted tiny">${formatNumber(item.participationsCount)} участий · ${formatNumber(item.registrationsCount)} записей</span>
        <span class="text-link small">Открыть карточку →</span>
      </div>
    </a>
  `;
}

export async function renderModerationList(ctx) {
  stopModerationAutoRefresh();
  const generation = ++moderationRefreshGeneration;
  if (!ctx.me.permissions.includes('MODERATION_VIEW_ALL')) {
    document.querySelector('[data-view]').innerHTML = accessDenied();
    return;
  }

  const view = document.querySelector('[data-view]');
  view.innerHTML = loadingBlock('Загружаем очередь модерации…');

  let events;
  try {
    events = await api(`/moderation/events?group=ALL&includeFinished=${moderationIncludeFinished}`);
  } catch (error) {
    if (generation === moderationRefreshGeneration) {
      view.innerHTML = emptyState('Не удалось загрузить очередь', error.message);
    }
    return;
  }
  if (generation !== moderationRefreshGeneration) {
    return;
  }
  events = Array.isArray(events) ? events : [];
  const priority = events.filter((item) => item.group === 'PRIORITY');
  const supervision = events.filter((item) => item.group === 'SUPERVISION');
  const changed = events.filter((item) => item.isChanged || item.isNew);
  const noIssues = events.filter((item) => item.agentNoIssues);

  const visible = events.filter((item) => {
    const matchesGroup = moderationGroup === 'ALL' || item.group === moderationGroup;
    const matchesType = moderationType === 'ALL' || item.currentVersionData?.verificationType === moderationType;
    return matchesGroup && matchesType;
  });

  view.innerHTML = `
    <div class="page-head">
      <div>
        <h1>Модерация мероприятий</h1>
        <p>Приоритетная очередь — заявки, на которые указал ИИ-агент. Лента надзора — все остальные решения с резюме агента. Публикация возможна только после вашего «Разрешить».</p>
      </div>
      <button class="btn btn--secondary" type="button" data-refresh-queue>${icon('refresh', 18)} Обновить</button>
    </div>

    <div class="row" style="margin-bottom:18px">
      ${statCard('в приоритете', priority.length, 'alert')}
      ${statCard('в надзоре', supervision.length, 'shield')}
      ${statCard('без вопросов', noIssues.length, 'check')}
      ${statCard('новых / изменённых', changed.length, 'spark')}
    </div>

    <div class="toolbar">
      <div class="segmented" data-group-tabs>
        <button type="button" class="${moderationGroup === 'ALL' ? 'is-active' : ''}" data-group="ALL">Все</button>
        <button type="button" class="${moderationGroup === 'PRIORITY' ? 'is-active' : ''}" data-group="PRIORITY">Приоритет <span class="muted tiny">${priority.length}</span></button>
        <button type="button" class="${moderationGroup === 'SUPERVISION' ? 'is-active' : ''}" data-group="SUPERVISION">Надзор <span class="muted tiny">${supervision.length}</span></button>
      </div>
      <div class="row" style="gap:10px">
        <div class="segmented" data-type-tabs>
          <button type="button" class="${moderationType === 'ALL' ? 'is-active' : ''}" data-mod-type="ALL">Все типы</button>
          <button type="button" class="${moderationType === 'SURVEY' ? 'is-active' : ''}" data-mod-type="SURVEY">Опрос</button>
          <button type="button" class="${moderationType === 'QR' ? 'is-active' : ''}" data-mod-type="QR">Очное (QR-код)</button>
          <button type="button" class="${moderationType === 'SECRET_WORD' ? 'is-active' : ''}" data-mod-type="SECRET_WORD">Очное (Кодом)</button>
        </div>
        <label class="checkbox small">
          <input type="checkbox" data-include-finished ${moderationIncludeFinished ? 'checked' : ''}>
          <span>Завершённые</span>
        </label>
      </div>
    </div>

    <div class="queue-list">
      ${visible.length === 0 ? emptyState('В очереди пусто', 'Все заявки разобраны. Новые появятся здесь автоматически.') : visible.map(queueCard).join('')}
    </div>
  `;

  const groupTabs = view.querySelector('[data-group-tabs]');
  const typeTabs = view.querySelector('[data-type-tabs]');
  groupTabs?.addEventListener('click', (event) => {
    const button = event.target.closest('[data-group]');
    if (!button) {
      return;
    }
    moderationGroup = button.dataset.group;
    renderModerationList(ctx);
  });
  typeTabs?.addEventListener('click', (event) => {
    const button = event.target.closest('[data-mod-type]');
    if (!button) {
      return;
    }
    moderationType = button.dataset.modType;
    renderModerationList(ctx);
  });
  view.querySelector('[data-include-finished]')?.addEventListener('change', (event) => {
    moderationIncludeFinished = event.target.checked;
    renderModerationList(ctx);
  });
  view.querySelector('[data-refresh-queue]')?.addEventListener('click', () => renderModerationList(ctx));

  scheduleModerationAutoRefresh(ctx, events, generation);
}

function riskFlagsBlock(decision) {
  const flags = Array.isArray(decision?.riskFlags) ? decision.riskFlags : [];
  if (flags.length === 0) {
    return '<p class="muted small">Рисков не найдено.</p>';
  }
  return `
    <div class="risk-list">
      ${flags.map((flag) => `
        <div class="risk-item">
          ${escapeHtml(flag.comment || flag.code)}
          ${flag.field ? `<div class="tiny muted" style="margin-top:3px">Поле: <code>${escapeHtml(flag.field)}</code>${flag.code ? ` · <code>${escapeHtml(flag.code)}</code>` : ''}</div>` : ''}
        </div>
      `).join('')}
    </div>
  `;
}

function checkResultsBlock(decision) {
  const results = Array.isArray(decision?.checkResults) ? decision.checkResults : [];
  if (results.length === 0) {
    return '';
  }
  return `
    <div class="check-list">
      ${results.map((check) => `
        <div class="check-item">
          ${check.status === 'PASS' ? icon('check', 16) : icon('alert', 16)}
          <span><strong>${escapeHtml(check.code)}</strong> — ${escapeHtml(check.message || check.status)}</span>
        </div>
      `).join('')}
    </div>
  `;
}

function decisionForm(item) {
  const published = item.activeDecision?.source === 'MODERATOR' && item.activeDecision?.verdict === 'ALLOW';
  const hasParticipations = Number(item.participationsCount) > 0;
  return `
    <section class="agent-insight">
      <h2>Решение модератора</h2>
      <p class="muted small">Версия ${item.currentVersion}. Проверьте данные и вынесите решение.</p>
      <form class="decision-form" data-decision-form>
        <div class="decision-options">
          <label class="decision-option">
            <input type="radio" name="verdict" value="ALLOW" checked>
            <strong>Разрешить</strong>
            <span>Опубликовать мероприятие</span>
          </label>
          <label class="decision-option">
            <input type="radio" name="verdict" value="REVIEW">
            <strong>Вернуть</strong>
            <span>На доработку организатору</span>
          </label>
          <label class="decision-option">
            <input type="radio" name="verdict" value="DENY">
            <strong>Запретить</strong>
            <span>Отклонить или отозвать</span>
          </label>
        </div>
        <label class="field" data-reason-field hidden>
          <span>Причина запрета *</span>
          <textarea class="textarea" name="reason" placeholder="Почему мероприятие нельзя публиковать"></textarea>
        </label>
        <label class="field" data-comment-field hidden>
          <span>Комментарий организатору *</span>
          <textarea class="textarea" name="organizerComment" placeholder="Что нужно исправить"></textarea>
        </label>
        <label class="field" data-points-field ${published && hasParticipations ? '' : 'hidden'}>
          <span>Что делать с баллами?</span>
          <select class="select" name="pointsPolicy">
            <option value="KEEP">Оставить баллы участникам</option>
            <option value="REVOKE">Изъять баллы у участников</option>
          </select>
        </label>
        <button class="btn btn--accent btn--wide" type="submit">${icon('shield', 18)} Вынести решение</button>
      </form>
    </section>
  `;
}

const DIFF_FIELD_LABELS = {
  title: 'Название',
  description: 'Описание',
  imageUrl: 'Картинка',
  points: 'Баллы',
  startsAt: 'Начало',
  endsAt: 'Окончание',
  verificationType: 'Тип подтверждения',
  secretWord: 'Секретное слово',
  slots: 'Количество мест',
  surveyQuestions: 'Вопросы опроса',
};

function formatDiffValue(value) {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  if (typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean') {
    return String(value);
  }
  return JSON.stringify(value, null, 2);
}

function diffBlock(changes) {
  if (changes.length === 0) {
    return '<p class="muted small">Изменений между версиями нет.</p>';
  }
  return `
    <div class="diff-list">
      ${changes.map((change) => `
        <div class="diff-item">
          <div class="diff-item__field">${escapeHtml(DIFF_FIELD_LABELS[change.field] ?? change.field)}</div>
          <div class="diff-item__values">
            <div class="diff-item__value"><span class="muted tiny">Было</span><br><span style="white-space:pre-wrap">${escapeHtml(formatDiffValue(change.oldValue))}</span></div>
            <div class="diff-item__value"><span class="muted tiny">Стало</span><br><span style="white-space:pre-wrap">${escapeHtml(formatDiffValue(change.newValue))}</span></div>
          </div>
        </div>
      `).join('')}
    </div>
  `;
}

function versionDataBlock(item) {
  const version = item.currentVersionData ?? {};
  return `
    <section class="event-card-panel">
      <h2>Данные текущей версии</h2>
      <div class="event-cover" style="min-height:240px;margin-bottom:16px">
        ${imageMarkup(version.imageUrl, version.verificationType, version.title)}
        <div class="event-cover__content">
          <span class="pill pill--dark">${escapeHtml(typeLabel(version.verificationType))}</span>
          <h1 style="font-size:26px">${escapeHtml(version.title || 'Мероприятие')}</h1>
          <div class="event-cover__meta">
            <span>${icon('calendar', 16)} ${escapeHtml(formatDateRange(version.startsAt, version.endsAt))}</span>
            <span>${icon('star', 16)} ${escapeHtml(pointsLabel(version.points))}</span>
          </div>
        </div>
      </div>
      <p class="event-description">${escapeHtml(version.description || 'Описание отсутствует.')}</p>
      <div class="fact-list" style="margin-top:14px">
        <div class="fact"><div class="fact__label">Тип</div><div class="fact__value">${escapeHtml(typeLabel(version.verificationType))}</div></div>
        <div class="fact"><div class="fact__label">Баллы</div><div class="fact__value">${escapeHtml(pointsLabel(version.points))}</div></div>
        <div class="fact"><div class="fact__label">Версия</div><div class="fact__value">v${item.currentVersion}</div></div>
        <div class="fact"><div class="fact__label">Организатор</div><div class="fact__value">${escapeHtml(item.organizerId)}</div></div>
        ${version.slots != null ? `<div class="fact"><div class="fact__label">Мест</div><div class="fact__value">${version.slots}</div></div>` : ''}
        ${version.secretWord ? `<div class="fact"><div class="fact__label">Секретное слово</div><div class="fact__value"><span class="secret-word">${escapeHtml(version.secretWord)}</span></div></div>` : ''}
      </div>
      ${Array.isArray(version.surveyQuestions) && version.surveyQuestions.length > 0 ? `
        <div class="form-section">
          <div class="form-section__title">Вопросы опроса</div>
          <div class="stack">
            ${version.surveyQuestions.map((question) => `
              <div class="question">
                <div class="question__title">${escapeHtml(question.text)}</div>
                <div class="muted tiny" style="margin-top:4px">${escapeHtml(question.type === 'MULTI_CHOICE' ? 'Несколько вариантов' : 'Один вариант')}${question.required ? ' · обязательный' : ''}</div>
                <ul style="margin-top:8px;padding-left:18px;list-style:disc;font-size:13px" class="muted">
                  ${(question.options ?? []).map((option) => `<li>${escapeHtml(option.text)}</li>`).join('')}
                </ul>
              </div>
            `).join('')}
          </div>
        </div>
      ` : ''}
    </section>
  `;
}

function historyBlock(item) {
  const decisions = Array.isArray(item.decisionHistory) ? item.decisionHistory : [];
  const versions = Array.isArray(item.versionHistory) ? item.versionHistory : [];
  return `
    <section class="event-card-panel">
      <h2>История решений</h2>
      ${decisions.length === 0 ? '<p class="muted small">Решений пока нет.</p>' : `
        <div class="history-list">
          ${decisions.map((decision) => `
            <div class="history-item ${decision.eventVersion === item.currentVersion ? 'is-current' : ''}">
              <div class="history-item__head">
                <span class="${verdictClass(decision.verdict)}">${escapeHtml(verdictLabel(decision.verdict))}</span>
                <span class="pill">${escapeHtml(sourceLabel(decision.source))}</span>
                <span class="muted tiny">v${decision.eventVersion}</span>
              </div>
              <div class="history-item__meta">${escapeHtml(formatDateTime(decision.createdAt))}</div>
              ${decision.summary ? `<div class="small" style="margin-top:6px">${escapeHtml(decision.summary)}</div>` : ''}
              ${decision.reason ? `<div class="small" style="margin-top:4px"><strong>Причина:</strong> ${escapeHtml(decision.reason)}</div>` : ''}
              ${decision.organizerComment ? `<div class="small" style="margin-top:4px"><strong>Комментарий:</strong> ${escapeHtml(decision.organizerComment)}</div>` : ''}
              ${decision.pointsPolicy ? `<div class="small" style="margin-top:4px"><strong>Баллы:</strong> ${decision.pointsPolicy === 'REVOKE' ? 'изъяты' : 'оставлены'}</div>` : ''}
            </div>
          `).join('')}
        </div>
      `}
      <div class="form-section">
        <div class="form-section__title">Версии</div>
        ${versions.length === 0 ? '<p class="muted small">Версий пока нет.</p>' : `
          <div class="history-list">
            ${versions.slice().reverse().map((version) => `
              <div class="history-item ${version.version === item.currentVersion ? 'is-current' : ''}">
                <div class="history-item__head"><strong>Версия ${version.version}</strong><span class="pill">${escapeHtml(version.status)}</span></div>
                <div class="history-item__meta">${escapeHtml(version.title)} · ${escapeHtml(formatDateTime(version.createdAt))} · ${escapeHtml(pointsLabel(version.points))}</div>
              </div>
            `).join('')}
          </div>
        `}
      </div>
    </section>
  `;
}

export async function renderModerationDetail(ctx, eventId) {
  if (!ctx.me.permissions.includes('MODERATION_VIEW_ALL')) {
    document.querySelector('[data-view]').innerHTML = accessDenied();
    return;
  }

  const view = document.querySelector('[data-view]');
  view.innerHTML = loadingBlock('Открываем карточку модерации…');

  let item;
  try {
    item = await api(`/moderation/events/${encodeURIComponent(eventId)}`);
  } catch (error) {
    view.innerHTML = `
      <div class="breadcrumbs"><a href="#/moderation">Модерация</a><span>/</span><span>Карточка</span></div>
      ${emptyState('Не удалось открыть карточку', error.message, '<a class="btn btn--secondary" href="#/moderation">Вернуться в очередь</a>')}
    `;
    return;
  }

  const decision = item.activeDecision;
  const agentDecision = [...(Array.isArray(item.decisionHistory) ? item.decisionHistory : [])]
    .reverse()
    .find((entry) => entry.source === 'AGENT' && entry.eventVersion === item.currentVersion) ?? null;
  const version = item.currentVersionData ?? {};

  view.innerHTML = `
    <div class="breadcrumbs">
      <a href="#/moderation">Модерация</a><span>/</span><span>${escapeHtml(version.title || 'Карточка')}</span>
    </div>
    <div class="page-head">
      <div>
        <h1>${escapeHtml(version.title || 'Мероприятие')}</h1>
        <p>Версия ${item.currentVersion} · организатор ${escapeHtml(item.organizerId)} · ${escapeHtml(groupLabel(item.group))}</p>
      </div>
      <div class="row">
        ${groupPill(item.group)}
        ${item.agentNoIssues ? '<span class="pill pill--success">Агент: вопросов нет</span>' : ''}
        <a class="btn btn--secondary btn--small" href="#/moderation">${icon('arrow', 16)} Назад</a>
      </div>
    </div>

    ${decision?.source === 'AGENT' && decision?.verdict === 'ALLOW' ? '<div class="alert alert--success" style="margin-bottom:16px"><strong>Мероприятие ждёт публикации</strong>ИИ-агент не нашёл вопросов, но публикация произойдёт только после вашего решения «Разрешить».</div>' : ''}
    ${decision?.source === 'AGENT' && decision?.verdict === 'REVIEW' ? '<div class="alert alert--warning" style="margin-bottom:16px"><strong>Нужно ваше решение</strong>Агент отправил заявку в приоритетную очередь. Ознакомьтесь с рисками и примите решение.</div>' : ''}

    <div class="moderation-layout">
      <div class="event-main">
        ${versionDataBlock(item)}
        <section class="agent-insight">
          <div class="spread">
            <h2>Заключение ИИ-агента</h2>
            ${agentDecision ? `<div class="row" style="gap:6px"><span class="${verdictClass(agentDecision.verdict)}">${escapeHtml(verdictLabel(agentDecision.verdict))}</span><span class="pill">${escapeHtml(sourceLabel(agentDecision.source))}</span></div>` : ''}
          </div>
          ${agentDecision ? `
            <div class="agent-insight__block">
              <div class="agent-insight__label">Резюме для ленты надзора</div>
              <div>${escapeHtml(agentDecision.summary || 'Резюме не заполнено.')}</div>
            </div>
            <div class="agent-insight__block">
              <div class="agent-insight__label">Обоснование</div>
              <div class="muted">${escapeHtml(agentDecision.reasoning || 'Обоснование не заполнено.')}</div>
            </div>
            <div class="agent-insight__block">
              <div class="agent-insight__label">Риски</div>
              ${riskFlagsBlock(agentDecision)}
            </div>
            <div class="agent-insight__block">
              <div class="agent-insight__label">Результаты скрипт-проверок</div>
              ${checkResultsBlock(agentDecision) || '<p class="muted small">Нет данных о проверках.</p>'}
            </div>
            ${agentDecision.organizerComment ? `<div class="agent-insight__block"><div class="agent-insight__label">Комментарий организатору</div><div class="alert alert--warning">${escapeHtml(agentDecision.organizerComment)}</div></div>` : ''}
            ${agentDecision.reason ? `<div class="agent-insight__block"><div class="agent-insight__label">Причина отказа</div><div class="alert alert--danger">${escapeHtml(agentDecision.reason)}</div></div>` : ''}
          ` : '<p class="muted small" style="margin-top:12px">Решения по текущей версии пока нет.</p>'}
        </section>

        <section class="event-card-panel">
          <div class="spread">
            <h2>Сравнение версий</h2>
            <button class="btn btn--secondary btn--small" type="button" data-load-diff>${icon('filter', 16)} Показать diff</button>
          </div>
          <div data-diff style="margin-top:14px"><p class="muted small">Сравним текущую версию с предыдущей.</p></div>
        </section>

        ${historyBlock(item)}
      </div>
      <aside class="event-aside">
        <section class="event-card-panel">
          <h2>Сводка</h2>
          <div class="fact-list">
            <div class="fact"><div class="fact__label">Версия</div><div class="fact__value">v${item.currentVersion}</div></div>
            <div class="fact"><div class="fact__label">Участий</div><div class="fact__value">${formatNumber(item.participationsCount)}</div></div>
            <div class="fact"><div class="fact__label">Записей</div><div class="fact__value">${formatNumber(item.registrationsCount)}</div></div>
            <div class="fact"><div class="fact__label">Просмотрено</div><div class="fact__value">${item.moderatorSeenVersion === 0 ? 'нет' : `до v${item.moderatorSeenVersion}`}</div></div>
          </div>
          ${item.isNew ? '<div class="alert alert--danger" style="margin-top:12px">Новая заявка — вы первый модератор, который её открыл.</div>' : ''}
          ${item.isChanged ? '<div class="alert alert--warning" style="margin-top:12px">Заявка изменена после последнего просмотра.</div>' : ''}
        </section>
        ${decisionForm(item)}
      </aside>
    </div>
  `;

  const form = view.querySelector('[data-decision-form]');
  const reasonField = view.querySelector('[data-reason-field]');
  const commentField = view.querySelector('[data-comment-field]');
  const pointsField = view.querySelector('[data-points-field]');
  const canApplyPoints = item.activeDecision?.source === 'MODERATOR'
    && item.activeDecision?.verdict === 'ALLOW'
    && Number(item.participationsCount) > 0;
  const syncFields = () => {
    const verdict = form.querySelector('input[name=verdict]:checked')?.value;
    if (reasonField) {
      reasonField.hidden = verdict !== 'DENY';
    }
    if (commentField) {
      commentField.hidden = verdict !== 'REVIEW';
    }
    if (pointsField) {
      pointsField.hidden = verdict !== 'DENY' || !canApplyPoints;
    }
  };
  form?.querySelectorAll('input[name=verdict]').forEach((radio) => radio.addEventListener('change', syncFields));
  syncFields();

  form?.addEventListener('submit', async (submitEvent) => {
    submitEvent.preventDefault();
    const verdict = form.querySelector('input[name=verdict]:checked')?.value;
    const reason = form.querySelector('[name=reason]')?.value.trim() ?? '';
    const organizerComment = form.querySelector('[name=organizerComment]')?.value.trim() ?? '';
    const pointsPolicy = canApplyPoints && verdict === 'DENY'
      ? form.querySelector('[name=pointsPolicy]')?.value || null
      : null;
    if (verdict === 'DENY' && !reason) {
      toast('Для запрета нужна причина', 'warning');
      return;
    }
    if (verdict === 'REVIEW' && !organizerComment) {
      toast('Для возврата нужен комментарий организатору', 'warning');
      return;
    }

    const publish = verdict === 'ALLOW';
    const confirmed = await confirmDialog({
      title: publish ? 'Опубликовать мероприятие?' : verdict === 'DENY' ? 'Запретить мероприятие?' : 'Вернуть организатору?',
      message: publish
        ? 'Мероприятие станет доступно жителям в каталоге. Это единственный способ публикации.'
        : verdict === 'DENY'
          ? 'Мероприятие будет скрыто. Если по нему уже начислены баллы, выберите политику баллов.'
          : 'Организатор получит комментарий и сможет подготовить новую версию.',
      confirmLabel: publish ? 'Разрешить и опубликовать' : verdict === 'DENY' ? 'Запретить' : 'Вернуть',
      danger: verdict === 'DENY',
    });
    if (!confirmed) {
      return;
    }

    const submitButton = form.querySelector('button[type=submit]');
    submitButton.disabled = true;
    try {
      await api(`/moderation/events/${encodeURIComponent(item.id)}/decisions`, {
        method: 'POST',
        body: {
          expectedVersion: item.currentVersion,
          verdict,
          reason: verdict === 'DENY' ? reason : null,
          organizerComment: verdict === 'REVIEW' ? organizerComment : null,
          pointsPolicy: verdict === 'DENY' ? pointsPolicy : null,
        },
      });
      toast(publish ? 'Мероприятие опубликовано' : verdict === 'DENY' ? 'Мероприятие отклонено' : 'Заявка возвращена организатору', publish ? 'success' : 'info');
      await renderModerationDetail(ctx, item.id);
    } catch (error) {
      toast(error.message, 'error');
      submitButton.disabled = false;
    }
  });

  view.querySelector('[data-load-diff]')?.addEventListener('click', async (clickEvent) => {
    const button = clickEvent.currentTarget;
    const container = view.querySelector('[data-diff]');
    button.disabled = true;
    try {
      const diff = await api(`/moderation/events/${encodeURIComponent(item.id)}/diff`);
      container.innerHTML = diffBlock(Array.isArray(diff.changes) ? diff.changes : []);
    } catch (error) {
      toast(error.message, 'error');
    } finally {
      button.disabled = false;
    }
  });
}

export async function renderAudit(ctx) {
  if (!ctx.me.permissions.includes('AUDIT_VIEW')) {
    document.querySelector('[data-view]').innerHTML = accessDenied();
    return;
  }

  const view = document.querySelector('[data-view]');
  view.innerHTML = loadingBlock('Загружаем журнал аудита…');

  let page;
  try {
    page = await api('/moderation/audit-logs?size=100');
  } catch (error) {
    view.innerHTML = emptyState('Не удалось загрузить журнал', error.message);
    return;
  }
  const items = Array.isArray(page?.items) ? page.items : [];

  view.innerHTML = `
    <div class="page-head">
      <div>
        <h1>Журнал аудита</h1>
        <p>Все решения скриптов, агента и модераторов сохраняются в неизменяемом журнале.</p>
      </div>
      <span class="pill pill--accent">${formatNumber(page?.totalElements ?? items.length)} записей</span>
    </div>
    <section class="event-card-panel">
      ${items.length === 0 ? emptyState('Записей пока нет') : `
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Время</th><th>Кто</th><th>Действие</th><th>Объект</th><th>Детали</th></tr></thead>
            <tbody>
              ${items.map((item) => `
                <tr>
                  <td class="muted">${escapeHtml(formatDateTime(item.ts))}</td>
                  <td><strong>${escapeHtml(item.actor)}</strong></td>
                  <td>${escapeHtml(item.action)}</td>
                  <td>${escapeHtml(item.entity)}<div class="muted tiny">${escapeHtml(item.entityId)}</div></td>
                  <td>${escapeHtml(item.details)}</td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `}
    </section>
  `;
}
