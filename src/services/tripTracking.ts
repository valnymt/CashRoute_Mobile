import { AppState, NativeModules, PermissionsAndroid, Platform } from 'react-native';
import { API_BASE_URL } from './apiBaseUrl';
import { getToken } from './authStorage';

export const androidTripTracking = Platform.OS === 'android'
  ? NativeModules.CashRouteTripLocation as {
    start(reference: string, url: string, token: string): Promise<void>;
    stop(): void;
    lastUpload(reference: string): Promise<number>;
  } | undefined
  : undefined;

let permissionRequest: Promise<boolean> | undefined;

export function requestTripLocationPermission(): Promise<boolean> {
  const fine = PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION;
  const coarse = PermissionsAndroid.PERMISSIONS.ACCESS_COARSE_LOCATION;
  permissionRequest ??= (async () => {
    if (await PermissionsAndroid.check(fine) || await PermissionsAndroid.check(coarse)) return true;
    const result = await PermissionsAndroid.requestMultiple([fine, coarse]);
    return [result[fine], result[coarse]].includes(PermissionsAndroid.RESULTS.GRANTED);
  })().finally(() => { permissionRequest = undefined; });
  return permissionRequest;
}

export function trackAndroidTrip(reference: string) {
  if (!androidTripTracking) return;
  let active = true;
  let starting = false;
  let prompted = false;

  const start = async () => {
    if (!active || starting || AppState.currentState === 'background') return;
    starting = true;
    const fine = PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION;
    const coarse = PermissionsAndroid.PERMISSIONS.ACCESS_COARSE_LOCATION;

    try {
      let allowed = await PermissionsAndroid.check(fine) || await PermissionsAndroid.check(coarse);
      if (!allowed && !prompted) {
        prompted = true;
        allowed = await requestTripLocationPermission();
      }
      const token = allowed ? await getToken() : null;
      if (active && token && AppState.currentState !== 'background') {
        await androidTripTracking?.start(reference,
          `${API_BASE_URL}/trips/${encodeURIComponent(reference)}/location`, token);
      }
    } catch (error) {
      console.warn('Could not start CashRoute location sharing', error);
    } finally {
      starting = false;
    }
  };

  void start();
  const subscription = AppState.addEventListener('change', state => {
    if (state === 'active') void start();
  });
  return () => {
    active = false;
    subscription.remove();
    androidTripTracking.stop();
  };
}
