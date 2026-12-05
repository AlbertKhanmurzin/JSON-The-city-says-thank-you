export const TYPE_LABELS = {
  SURVEY: 'Опрос',
  QR: 'Очное (подтверждение по QR-коду)',
  SECRET_WORD: 'Очное (подтверждение по кодовому слову)',
};

export const TYPE_SHORT_LABELS = {
  SURVEY: 'Опрос',
  QR: 'Очное (подтверждение по QR-коду)',
  SECRET_WORD: 'Очное (подтверждение по кодовому слову)',
};

export const ROLE_LABELS = {
  RESIDENT: 'Житель',
  ORGANIZER: 'Организатор',
  MODERATOR: 'Модератор',
};

export const ORGANIZER_STATUS_LABELS = {
  CHECKING: 'Проверяется',
  PENDING_MODERATION: 'Ожидает модератора',
  PUBLISHED: 'Опубликовано',
  NEEDS_REVISION: 'Нужна доработка',
  DENIED: 'Отклонено',
};

export const ORGANIZER_STATUS_CLASSES = {
  CHECKING: 'pill',
  PENDING_MODERATION: 'pill pill--accent',
  PUBLISHED: 'pill pill--success',
  NEEDS_REVISION: 'pill pill--warning',
  DENIED: 'pill pill--danger',
};

export const VERDICT_LABELS = {
  ALLOW: 'Разрешить',
  DENY: 'Запретить',
  REVIEW: 'Проверить',
};

export const VERDICT_CLASSES = {
  ALLOW: 'pill pill--success',
  DENY: 'pill pill--danger',
  REVIEW: 'pill pill--warning',
};

export const SOURCE_LABELS = {
  SCRIPT: 'Скрипт',
  AGENT: 'ИИ-агент',
  MODERATOR: 'Модератор',
};

const dateFormatter = new Intl.DateTimeFormat('ru-RU', {
  day: 'numeric',
  month: 'long',
  timeZone: 'Europe/Moscow',
});

const dateTimeFormatter = new Intl.DateTimeFormat('ru-RU', {
  day: 'numeric',
  month: 'long',
  hour: '2-digit',
  minute: '2-digit',
  timeZone: 'Europe/Moscow',
});

const timeFormatter = new Intl.DateTimeFormat('ru-RU', {
  hour: '2-digit',
  minute: '2-digit',
  timeZone: 'Europe/Moscow',
});

const shortDateTimeFormatter = new Intl.DateTimeFormat('ru-RU', {
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
  timeZone: 'Europe/Moscow',
});

export function escapeHtml(value) {
  return String(value ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#039;');
}

export function formatDate(iso) {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? '—' : dateFormatter.format(date);
}

export function formatDateTime(iso) {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? '—' : dateTimeFormatter.format(date);
}

export function formatShortDateTime(iso) {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? '—' : shortDateTimeFormatter.format(date);
}

export function formatTime(iso) {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? '—' : timeFormatter.format(date);
}

export function formatDateRange(startsAt, endsAt) {
  if (!startsAt || !endsAt) {
    return 'Даты не указаны';
  }
  const start = new Date(startsAt);
  const end = new Date(endsAt);
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
    return 'Даты не указаны';
  }
  const sameDay = start.toLocaleDateString('ru-RU', { timeZone: 'Europe/Moscow' })
    === end.toLocaleDateString('ru-RU', { timeZone: 'Europe/Moscow' });
  if (sameDay) {
    return `${formatDate(startsAt)}, ${formatTime(startsAt)}–${formatTime(endsAt)}`;
  }
  return `${formatDateTime(startsAt)} — ${formatDateTime(endsAt)}`;
}

export function isInPersonType(type) {
  return type === 'QR' || type === 'SECRET_WORD';
}

export function typeLabel(type) {
  return TYPE_LABELS[type] ?? type ?? 'Мероприятие';
}

export function roleLabel(role) {
  return ROLE_LABELS[role] ?? role ?? '';
}

export function statusLabel(status) {
  return ORGANIZER_STATUS_LABELS[status] ?? status ?? '';
}

export function statusClass(status) {
  return ORGANIZER_STATUS_CLASSES[status] ?? 'pill';
}

export function verdictLabel(verdict) {
  return VERDICT_LABELS[verdict] ?? verdict ?? '—';
}

export function verdictClass(verdict) {
  return VERDICT_CLASSES[verdict] ?? 'pill';
}

export function sourceLabel(source) {
  return SOURCE_LABELS[source] ?? source ?? '—';
}

export function initials(name) {
  const parts = String(name ?? '').trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) {
    return '?';
  }
  return parts.slice(0, 2).map((part) => part[0].toUpperCase()).join('');
}

export function isHttpUrl(value) {
  if (!value) {
    return false;
  }
  try {
    const url = new URL(value);
    return url.protocol === 'http:' || url.protocol === 'https:';
  } catch {
    return false;
  }
}

export function fallbackImage(type) {
  if (type === 'SURVEY') {
    return 'assets/events/2.jpeg';
  }
  if (type === 'SECRET_WORD') {
    return 'assets/events/5.jpeg';
  }
  return 'assets/events/1.jpeg';
}

export function imageMarkup(url, type, alt = '', className = '') {
  const fallback = fallbackImage(type);
  const source = isHttpUrl(url) ? url : fallback;
  return `<img class="${escapeHtml(className)}" src="${escapeHtml(source)}" alt="${escapeHtml(alt)}" loading="lazy" data-fallback="${fallback}">`;
}

export function installImageFallbacks(root = document) {
  root.querySelectorAll('img[data-fallback]').forEach((image) => {
    if (image.dataset.fallbackBound === 'true') {
      return;
    }
    image.dataset.fallbackBound = 'true';
    image.addEventListener('error', () => {
      image.src = image.dataset.fallback;
    });
  });
}

export function toDateTimeLocal(iso) {
  if (!iso) {
    return '';
  }
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return '';
  }
  const pad = (value) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

export function fromDateTimeLocal(value) {
  if (!value) {
    return null;
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

export function formatNumber(value) {
  return new Intl.NumberFormat('ru-RU').format(Number(value) || 0);
}

export function plural(count, one, few, many) {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (mod10 === 1 && mod100 !== 11) {
    return one;
  }
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
    return few;
  }
  return many;
}

export function pointsLabel(points) {
  const value = Number(points) || 0;
  return `${formatNumber(value)} ${plural(value, 'балл', 'балла', 'баллов')}`;
}

export function safeText(value, fallback = '—') {
  const text = String(value ?? '').trim();
  return text || fallback;
}

export function truncate(value, max = 160) {
  const text = String(value ?? '').trim();
  if (text.length <= max) {
    return text;
  }
  return `${text.slice(0, max - 1).trim()}…`;
}
