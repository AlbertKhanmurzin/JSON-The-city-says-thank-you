import { api } from '../api.js';
import {
  escapeHtml,
  imageMarkup,
  formatDateRange,
  isInPersonType,
  pointsLabel,
  safeText,
  typeLabel,
} from '../helpers.js';
import {
  catalogCard,
  emptyState,
  icon,
  loadingBlock,
  statCard,
  toast,
} from '../ui.js';

function pageHero(ctx, events) {
  const isResident = ctx.me.permissions.includes('EVENT_PARTICIPATE');
  const activeCount = events.filter((event) => event.badge === 'ACTIVE').length;
  const stats = [];

  if (isResident) {
    stats.push(statCard('баллов на счету', ctx.me.balance, 'coins'));
  }
  stats.push(statCard('мероприятий доступно', events.length, 'calendar'));
  stats.push(statCard('идут сейчас', activeCount, 'spark'));

  return `
    <section class="app-hero">
      <div class="app-hero__content">
        <span class="app-hero__badge">${icon('spark', 14)} Городские мероприятия</span>
        <h1>Город говорит спасибо</h1>
        <p>Участвуйте в городских событиях, подтверждайте участие и получайте баллы за полезные дела. Баллы можно обменять на награды от города и партнёров.</p>
        <div class="app-hero__actions">
          ${isResident ? '<a class="btn btn--white" href="#/rewards">Смотреть награды</a>' : ''}
          <a class="btn btn--outline" style="border-color:rgba(255,255,255,.5);color:#fff" href="#/catalog">Обновить каталог</a>
        </div>
        <div class="app-hero__stats">${stats.join('')}</div>
      </div>
    </section>
  `;
}

function renderToolbar(events) {
  const counts = {
    ALL: events.length,
    SURVEY: events.filter((event) => event.verificationType === 'SURVEY').length,
    IN_PERSON: events.filter((event) => isInPersonType(event.verificationType)).length,
  };
  return `
    <div class="toolbar">
      <div class="segmented" data-catalog-tabs>
        <button type="button" class="is-active" data-type="ALL">Все <span class="muted tiny">${counts.ALL}</span></button>
        <button type="button" data-type="SURVEY">Опрос <span class="muted tiny">${counts.SURVEY}</span></button>
        <button type="button" data-type="IN_PERSON">Очное <span class="muted tiny">${counts.IN_PERSON}</span></button>
      </div>
      <label class="search-field">
        ${icon('search', 18)}
        <span class="sr-only">Поиск мероприятий</span>
        <input class="input" type="search" placeholder="Найти мероприятие" data-catalog-search>
      </label>
    </div>
  `;
}

function bindCatalogFilters() {
  const tabs = document.querySelector('[data-catalog-tabs]');
  const search = document.querySelector('[data-catalog-search]');
  const grid = document.querySelector('[data-catalog-grid]');
  const empty = document.querySelector('[data-catalog-empty]');
  if (!grid) {
    return;
  }

  const cards = Array.from(grid.querySelectorAll('[data-event-card]'));
  let activeType = 'ALL';

  const apply = () => {
    const query = (search?.value ?? '').trim().toLowerCase();
    let visible = 0;
    cards.forEach((card) => {
      const matchesType = activeType === 'ALL' || card.dataset.type === activeType;
      const matchesQuery = !query || (card.dataset.search ?? '').includes(query);
      const show = matchesType && matchesQuery;
      card.hidden = !show;
      if (show) {
        visible += 1;
      }
    });
    if (empty) {
      empty.hidden = visible !== 0;
    }
  };

  tabs?.addEventListener('click', (event) => {
    const button = event.target.closest('[data-type]');
    if (!button) {
      return;
    }
    activeType = button.dataset.type;
    tabs.querySelectorAll('[data-type]').forEach((item) => {
      item.classList.toggle('is-active', item === button);
    });
    apply();
  });

  search?.addEventListener('input', apply);
}

export async function renderCatalog(ctx) {
  const view = document.querySelector('[data-view]');
  view.innerHTML = pageHero(ctx, []) + loadingBlock('Загружаем мероприятия…');

  let events;
  try {
    events = await api('/catalog/events');
  } catch (error) {
    view.innerHTML = pageHero(ctx, []) + emptyState('Не удалось загрузить каталог', error.message);
    return;
  }

  if (!Array.isArray(events)) {
    events = [];
  }
  events = events.slice().sort((left, right) => new Date(left.startsAt) - new Date(right.startsAt));

  const cards = events.map((event) => `
    <div data-event-card data-type="${isInPersonType(event.verificationType) ? 'IN_PERSON' : escapeHtml(event.verificationType)}" data-search="${escapeHtml(`${event.title} ${event.description} ${typeLabel(event.verificationType)}`.toLowerCase())}">
      ${catalogCard(event)}
    </div>
  `).join('');

  view.innerHTML = `
    ${pageHero(ctx, events)}
    <div class="page-head">
      <div>
        <h1>Мероприятия</h1>
        <p>Выберите событие и подтвердите участие удобным способом. Баллы начисляются автоматически.</p>
      </div>
      <a class="btn btn--secondary" href="#/catalog">${icon('refresh', 18)} Обновить</a>
    </div>
    ${renderToolbar(events)}
    <div class="catalog-grid" data-catalog-grid>${cards}</div>
    <div data-catalog-empty ${events.length === 0 ? '' : 'hidden'}>${emptyState(events.length === 0 ? 'Мероприятий пока нет' : 'Ничего не найдено', events.length === 0 ? 'Загляните позже — город готовит новые события.' : 'Попробуйте изменить фильтр или поисковый запрос.')}</div>
  `;

  bindCatalogFilters();
}

function participationPanel(event) {
  if (event.myParticipationStatus) {
    const points = pointsLabel(event.points);
    return `
      <div class="event-card-panel">
        <div class="alert alert--success">
          <strong>${icon('check', 16)} Участие подтверждено</strong>
          ${escapeHtml(`Вам начислено ${points}. Спасибо, что сделали город лучше!`)}
        </div>
        <a class="btn btn--secondary btn--wide" href="#/me">Мои участия и баллы</a>
      </div>
    `;
  }

  if (event.verificationType === 'SURVEY') {
    if (!event.participationOpen) {
      return `
        <div class="event-card-panel">
          <h2>Опрос</h2>
          <div class="alert alert--warning">Окно прохождения опроса закрыто. Опрос доступен с ${escapeHtml(formatDateRange(event.startsAt, event.endsAt))}.</div>
        </div>
      `;
    }
    const questions = Array.isArray(event.surveyQuestions) ? event.surveyQuestions : [];
    return `
      <div class="event-card-panel">
        <h2>Пройти опрос</h2>
        <form class="participation-form" data-survey-form>
          ${questions.map((question) => {
            const inputType = question.type === 'MULTI_CHOICE' ? 'checkbox' : 'radio';
            return `
              <fieldset class="question" data-question="${escapeHtml(question.id)}" data-required="${question.required ? 'true' : 'false'}">
                <legend class="question__title">${escapeHtml(question.text)}${question.required ? ' <span class="question__required">*</span>' : ''}</legend>
                <div class="question__options">
                  ${(question.options ?? []).map((option) => `
                    <label class="checkbox">
                      <input type="${inputType}" name="q-${escapeHtml(question.id)}" value="${escapeHtml(option.id)}">
                      <span>${escapeHtml(option.text)}</span>
                    </label>
                  `).join('')}
                </div>
              </fieldset>
            `;
          }).join('')}
          <div class="form-actions">
            <button class="btn btn--accent" type="submit">${icon('check', 18)} Отправить ответы</button>
          </div>
        </form>
      </div>
    `;
  }

  if (isInPersonType(event.verificationType)) {
    const isQr = event.verificationType === 'QR';
    const registered = event.myRegistrationStatus === 'REGISTERED';
    const slotsText = event.slotsTotal != null
      ? `${event.slotsAvailable} из ${event.slotsTotal} мест свободно`
      : '';
    const noSlots = event.slotsAvailable === 0;
    const registrationBlock = registered
      ? `<div class="alert alert--success"><strong>${icon('check', 16)} Вы записаны</strong>${isQr
          ? 'Покажите QR-код организатору на мероприятии.'
          : 'Запись подтверждает место. Секретное слово нужно будет ввести отдельно.'}</div>
         ${event.registrationWindowOpen
            ? `<button class="btn btn--secondary btn--wide" type="button" data-cancel-registration>${icon('alert', 18)} Отменить запись</button>`
            : ''}`
      : event.registrationOpen
        ? `<button class="btn btn--accent btn--wide" type="button" data-register>${icon('calendar', 18)} Записаться</button>`
        : !event.registrationWindowOpen
          ? `<div class="alert alert--warning">Запись закрыта: она доступна до начала и в первый час после начала мероприятия.</div>`
          : noSlots
            ? `<button class="btn btn--accent btn--wide" type="button" disabled>${icon('users', 18)} Мест нет</button>
               <p class="muted tiny" style="margin-top:8px">Все места заняты. Следите за отменёнными записями.</p>`
            : '';
    const actionBlock = isQr
      ? event.participationOpen
        ? `<form class="stack" data-checkin-form style="margin-top:16px">
            <label class="field">
              <span>QR-код с площадки</span>
              <input class="input" name="token" placeholder="qr_evt-…" autocomplete="off" required>
            </label>
            <button class="btn btn--secondary btn--wide" type="submit">${icon('qr', 18)} Подтвердить участие</button>
          </form>`
        : `<div class="alert" style="margin-top:16px">${escapeHtml(event.badge === 'UPCOMING'
            ? 'Подтверждение по QR-коду откроется в начале мероприятия.'
            : 'Окно подтверждения закрыто.')}</div>`
      : event.participationOpen
        ? `<p class="muted small" style="margin-top:16px">Слово объявляют на самом мероприятии. Введите его, чтобы подтвердить участие и получить баллы.</p>
           <form class="stack" data-secret-form>
             <label class="field">
               <span>Секретное слово</span>
               <input class="input" name="secretWord" placeholder="Введите слово" autocomplete="off" required>
             </label>
             <button class="btn btn--accent btn--wide" type="submit">${icon('check', 18)} Подтвердить участие</button>
           </form>`
        : `<div class="alert" style="margin-top:16px">${escapeHtml(event.badge === 'UPCOMING'
            ? 'Подтверждение секретным словом откроется в начале мероприятия.'
            : 'Окно подтверждения закрыто.')}</div>`;

    return `
      <div class="event-card-panel">
        <h2>${escapeHtml(typeLabel(event.verificationType))}</h2>
        <div class="alert">
          ${escapeHtml(isQr
            ? 'Запишитесь заранее или подтвердите участие по QR-коду на площадке.'
            : 'Запишитесь заранее, а на мероприятии введите секретное слово, чтобы подтвердить участие.')}
        </div>
        ${slotsText ? `<div class="fact"><div class="fact__label">Свободные места</div><div class="fact__value">${escapeHtml(slotsText)}</div></div>` : ''}
        ${registrationBlock}
        ${actionBlock}
      </div>
    `;
  }

  return '';
}

async function refreshDetail(ctx, eventId) {
  const event = await api(`/catalog/events/${encodeURIComponent(eventId)}`);
  ctx.setView(await detailMarkup(ctx, event));
  bindDetail(ctx, event);
}

async function detailMarkup(ctx, event) {
  const canParticipate = ctx.me.permissions.includes('EVENT_PARTICIPATE');
  const facts = [
    ['Тип участия', typeLabel(event.verificationType)],
    ['Когда', formatDateRange(event.startsAt, event.endsAt)],
    ['Баллы', pointsLabel(event.points)],
    isInPersonType(event.verificationType) && event.slotsTotal != null
      ? ['Мест', `${event.slotsAvailable} из ${event.slotsTotal}`]
      : ['Статус', event.badge === 'ACTIVE' ? 'Идёт сейчас' : 'Скоро'],
  ];

  return `
    <div class="breadcrumbs">
      <a href="#/catalog">Мероприятия</a><span>/</span><span>${escapeHtml(event.title)}</span>
    </div>
    <div class="event-layout">
      <div class="event-main">
        <section class="event-cover">
          ${imageMarkup(event.imageUrl, event.verificationType, event.title)}
          <div class="event-cover__content">
            <span class="pill pill--dark">${escapeHtml(typeLabel(event.verificationType))}</span>
            <h1>${escapeHtml(event.title)}</h1>
            <div class="event-cover__meta">
              <span>${icon('calendar', 16)} ${escapeHtml(formatDateRange(event.startsAt, event.endsAt))}</span>
              <span>${icon('star', 16)} ${escapeHtml(pointsLabel(event.points))}</span>
            </div>
          </div>
        </section>
        <section class="event-card-panel">
          <h2>О мероприятии</h2>
          <p class="event-description">${escapeHtml(safeText(event.description, 'Описание пока не добавлено.'))}</p>
          <div class="fact-list">
            ${facts.map(([label, value]) => `
              <div class="fact">
                <div class="fact__label">${escapeHtml(label)}</div>
                <div class="fact__value">${escapeHtml(value)}</div>
              </div>
            `).join('')}
          </div>
        </section>
      </div>
      <aside class="event-aside">
        <div class="event-card-panel">
          <div class="points-box">
            <span class="points-box__icon">${icon('coins', 24)}</span>
            <span>
              <span class="points-box__value">+${escapeHtml(pointsLabel(event.points))}</span>
              <span class="points-box__label">за подтверждённое участие</span>
            </span>
          </div>
        </div>
        ${canParticipate ? participationPanel(event) : `
          <div class="event-card-panel">
            <h2>Участие для жителей</h2>
            <div class="alert">Подтверждение участия и начисление баллов доступны пользователям с ролью «Житель».</div>
          </div>
        `}
      </aside>
    </div>
  `;
}

function bindDetail(ctx, event) {
  const form = document.querySelector('[data-survey-form]');
  form?.addEventListener('submit', async (submitEvent) => {
    submitEvent.preventDefault();
    const answers = [];
    let invalid = false;

    form.querySelectorAll('[data-question]').forEach((questionBlock) => {
      const questionId = questionBlock.dataset.question;
      const required = questionBlock.dataset.required === 'true';
      const selected = Array.from(questionBlock.querySelectorAll('input:checked')).map((input) => input.value);
      if (required && selected.length === 0) {
        invalid = true;
        questionBlock.style.outline = '2px solid var(--danger)';
        questionBlock.style.outlineOffset = '2px';
      } else {
        questionBlock.style.outline = '';
      }
      if (selected.length > 0) {
        answers.push({ questionId, selectedOptionIds: selected });
      }
    });

    if (invalid) {
      toast('Ответьте на все обязательные вопросы', 'warning');
      return;
    }

    const button = form.querySelector('button[type=submit]');
    button.disabled = true;
    try {
      const result = await api(`/events/${encodeURIComponent(event.id)}/survey-submissions`, {
        method: 'POST',
        body: { answers },
      });
      toast(`Ответы приняты. Начислено ${pointsLabel(result.pointsAccrued)}. Новый баланс: ${result.newBalance}.`, 'success');
      await ctx.refreshMe();
      await refreshDetail(ctx, event.id);
    } catch (error) {
      toast(error.message, 'error');
      button.disabled = false;
    }
  });

  document.querySelector('[data-register]')?.addEventListener('click', async (clickEvent) => {
    const button = clickEvent.currentTarget;
    button.disabled = true;
    try {
      await api(`/events/${encodeURIComponent(event.id)}/registrations`, { method: 'POST' });
      toast('Вы записаны на мероприятие', 'success');
      await refreshDetail(ctx, event.id);
    } catch (error) {
      toast(error.message, 'error');
      button.disabled = false;
    }
  });

  document.querySelector('[data-cancel-registration]')?.addEventListener('click', async (clickEvent) => {
    const button = clickEvent.currentTarget;
    button.disabled = true;
    try {
      await api(`/events/${encodeURIComponent(event.id)}/registrations/me`, { method: 'DELETE' });
      toast('Запись отменена', 'info');
      await refreshDetail(ctx, event.id);
    } catch (error) {
      toast(error.message, 'error');
      button.disabled = false;
    }
  });

  const checkinForm = document.querySelector('[data-checkin-form]');
  checkinForm?.addEventListener('submit', async (submitEvent) => {
    submitEvent.preventDefault();
    const token = new FormData(checkinForm).get('token')?.toString().trim();
    if (!token) {
      toast('Введите QR-код', 'warning');
      return;
    }
    const button = checkinForm.querySelector('button[type=submit]');
    button.disabled = true;
    try {
      const result = await api('/qr/check-in', { method: 'POST', body: { token } });
      toast(`Участие подтверждено. Начислено ${pointsLabel(result.pointsAccrued)}.${result.walkIn ? ' Засчитано как walk-in.' : ''}`, 'success');
      await ctx.refreshMe();
      await refreshDetail(ctx, event.id);
    } catch (error) {
      toast(error.message, 'error');
      button.disabled = false;
    }
  });

  const secretForm = document.querySelector('[data-secret-form]');
  secretForm?.addEventListener('submit', async (submitEvent) => {
    submitEvent.preventDefault();
    const secretWord = new FormData(secretForm).get('secretWord')?.toString() ?? '';
    if (!secretWord.trim()) {
      toast('Введите секретное слово', 'warning');
      return;
    }
    const button = secretForm.querySelector('button[type=submit]');
    button.disabled = true;
    try {
      const result = await api(`/events/${encodeURIComponent(event.id)}/secret-word-submissions`, {
        method: 'POST',
        body: { secretWord },
      });
      toast(`Секретное слово принято. Начислено ${pointsLabel(result.pointsAccrued)}. Новый баланс: ${result.newBalance}.`, 'success');
      await ctx.refreshMe();
      await refreshDetail(ctx, event.id);
    } catch (error) {
      toast(error.message, 'error');
      button.disabled = false;
    }
  });
}

export async function renderCatalogDetail(ctx, eventId) {
  const view = document.querySelector('[data-view]');
  view.innerHTML = loadingBlock('Загружаем мероприятие…');
  let event;
  try {
    event = await api(`/catalog/events/${encodeURIComponent(eventId)}`);
  } catch (error) {
    view.innerHTML = `
      <div class="breadcrumbs"><a href="#/catalog">Мероприятия</a><span>/</span><span>Мероприятие</span></div>
      ${emptyState('Мероприятие не найдено', error.status === 404 ? 'Возможно, оно ещё не опубликовано или уже завершилось.' : error.message, '<a class="btn btn--secondary" href="#/catalog">Вернуться в каталог</a>')}
    `;
    return;
  }

  view.innerHTML = await detailMarkup(ctx, event);
  bindDetail(ctx, event);
}
