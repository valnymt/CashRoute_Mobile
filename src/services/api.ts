import { API_BASE_URL } from './apiBaseUrl';
import { getToken, removeAuthData } from './authStorage';

const expiredSessionListeners = new Set<() => void>();
let rejectedToken: string | null = null;

export function onSessionExpired(listener: () => void): () => void {
    expiredSessionListeners.add(listener);
    return () => { expiredSessionListeners.delete(listener); };
}

async function handleAuthenticationFailure(status: number, token: string | null) {
    if (status !== 401 || !token || token === rejectedToken || await getToken() !== token) return;
    if (token === rejectedToken) return;
    rejectedToken = token;
    try {
        await removeAuthData();
    } finally {
        expiredSessionListeners.forEach(listener => listener());
    }
}

export class ApiError extends Error {
    status: number;

    constructor(message: string, status: number) {
        super(message);
        this.name = 'ApiError';
        this.status = status;
    }
}

export async function apiRequest<T>(
    endpoint: string,
    options: RequestInit = {},
    token?: string,
): Promise<T> {
    // Use the explicitly supplied token, or retrieve the saved token.
    const authToken = endpoint === '/token' ? null : (token ?? await getToken());

    const response = await fetch(`${API_BASE_URL}${endpoint}`, {
        credentials: 'omit',
        ...options,
        headers: {
            Accept: 'application/json',
            ...(options.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
            ...(authToken
                ? { Authorization: `Bearer ${authToken}` }
                : {}),
            ...options.headers,
        },
    });

    await handleAuthenticationFailure(response.status, authToken);

    if (response.status === 204) {
        return undefined as T;
    }

    const responseText = await response.text();

    let data: any = {};

    try {
        data = responseText ? JSON.parse(responseText) : {};
    } catch {
        throw new Error('The server returned an invalid response.');
    }

    if (!response.ok) {
        throw new ApiError(
            data.message || 'Something went wrong.',
            response.status,
        );
    }

    return data as T;
}

export async function apiUpload<T>(
    endpoint: string,
    formData: FormData,
    token?: string,
): Promise<T> {
    const authToken = endpoint === '/token' ? null : (token ?? await getToken());

    const response = await fetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        credentials: 'omit',
        headers: {
            Accept: 'application/json',
            ...(authToken
                ? { Authorization: `Bearer ${authToken}` }
                : {}),
            // Don't set Content-Type here.
            // fetch will add multipart/form-data with its boundary.
        },
        body: formData,
    });

    await handleAuthenticationFailure(response.status, authToken);

    if (response.status === 204) {
        return undefined as T;
    }

    const responseText = await response.text();
    let data: any = {};

    try {
        data = responseText ? JSON.parse(responseText) : {};
    } catch {
        throw new Error('The server returned an invalid response.');
    }

    if (!response.ok) {
        throw new ApiError(
            data.message || 'Something went wrong.',
            response.status,
        );
    }

    return data as T;
}
