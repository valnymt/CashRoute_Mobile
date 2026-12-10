import { NativeModules, Platform, TurboModuleRegistry } from 'react-native';
import { API_BASE_URL as configuredBaseUrl } from '../config/api';

const apiPath = '/CashRoute/Cashroute_backend/public/api';

function developmentApiBaseUrl(): string {
  const source = TurboModuleRegistry.get('SourceCode') ?? NativeModules.SourceCode;
  const scriptUrl = (source?.getConstants?.().scriptURL ?? source?.scriptURL) as string | undefined;
  const metroHost = scriptUrl?.match(/^https?:\/\/(\[[^\]]+\]|[^/:]+)/i)?.[1];
  const host = metroHost ?? '127.0.0.1';

  if (Platform.OS === 'android' && ['localhost', '127.0.0.1', '[::1]'].includes(host)) {
    return `http://127.0.0.1:8080${apiPath}`;
  }

  return `http://${host}${apiPath}`;
}

export const API_BASE_URL = __DEV__ ? developmentApiBaseUrl() : configuredBaseUrl;
