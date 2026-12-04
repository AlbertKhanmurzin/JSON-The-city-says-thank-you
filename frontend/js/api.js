const API_PREFIX = '/api/v1';
const USER_STORAGE_KEY = 'cityThanks.demoUser';

export class ApiError extends Error {
  constructor(status, code, message, details = null) {
    super(message || 'Не удалось выполнить запрос');
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

function readSavedUser() {
  try {
    return window.localStorage.getItem(USER_STORAGE_KEY);
  } catch {
    return null;
  }
}

let currentDemoUser = readSavedUser() || 'resident';

export function getDemoUser() {
  return currentDemoUser;
}

export function setDemoUser(login) {
  currentDemoUser = login;
  try {
    window.localStorage.setItem(USER_STORAGE_KEY, login);
  } catch {
    // localStorage может быть недоступен — демо продолжит работать без сохранения выбора.
  }
}

async function parseResponse(response) {
  const text = await response.text();
  if (!text) {
    return null;
  }
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}

export async function api(path, options = {}) {
  const { method = 'GET', body, user = currentDemoUser, headers: extraHeaders = {} } = options;
  const headers = {
    Accept: 'application/json',
    'X-Demo-User': user,
    ...extraHeaders,
  };
  const init = { method, headers };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    init.body = JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(`${API_PREFIX}${path}`, init);
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', 'Сервис недоступен. Запустите backend на порту 8080.');
  }

  const payload = await parseResponse(response);
  if (!response.ok) {
    const code = payload && typeof payload === 'object' ? payload.code : null;
    const message = payload && typeof payload === 'object' && payload.message
      ? payload.message
      : `Ошибка ${response.status}`;
    throw new ApiError(response.status, code, message, payload?.details ?? null);
  }
  return payload;
}

export async function fetchDemoUsers() {
  let response;
  try {
    response = await fetch(`${API_PREFIX}/auth/demo-users`, { headers: { Accept: 'application/json' } });
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', 'Сервис недоступен. Запустите backend на порту 8080.');
  }
  const payload = await parseResponse(response);
  if (!response.ok) {
    throw new ApiError(response.status, payload?.code, payload?.message ?? 'Не удалось получить демо-пользователей');
  }
  return payload;
}

export function isUnauthorized(error) {
  return error instanceof ApiError && error.status === 401;
}

export function isForbidden(error) {
  return error instanceof ApiError && error.status === 403;
}
