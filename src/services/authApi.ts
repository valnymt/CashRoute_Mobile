import { apiRequest } from './api';

export interface AuthResponse {
    token: string;
    user: Record<string, unknown>;
}

export async function login(
    username: string,
    password: string,
): Promise<AuthResponse> {
    const session = await apiRequest<AuthResponse>('/token', {
        method: 'POST',
        body: JSON.stringify({
            username,
            password,
            device_name: 'CashRoute Android',
        }),
    });
    if (!session.token) throw new Error('CashRoute did not return a session. Please try signing in again.');
    await apiRequest('/me', {}, session.token);
    return session;
}
