import { createContext, useCallback, useEffect, useRef, useState } from 'react';

export const LocationContext = createContext(null);

const MAX_USABLE_ACCURACY_METERS = 150;

export function LocationProvider({ children }) {
  const [permissionState, setPermissionState] = useState('prompt'); // prompt | granted | denied | unavailable | unsupported
  const [position, setPosition] = useState(null);
  const [gpsError, setGpsError] = useState(null);
  const [isOnline, setIsOnline] = useState(() => (typeof navigator !== 'undefined' ? navigator.onLine : true));
  const [isWatching, setIsWatching] = useState(false);

  const watchIdRef = useRef(null);

  useEffect(() => {
    const onOnline = () => setIsOnline(true);
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);

    if (typeof navigator !== 'undefined' && navigator.permissions?.query) {
      navigator.permissions
        .query({ name: 'geolocation' })
        .then((status) => {
          setPermissionState(status.state);
          status.onchange = () => setPermissionState(status.state);
        })
        .catch(() => {});
    } else if (typeof navigator === 'undefined' || !navigator.geolocation) {
      setPermissionState('unsupported');
    }

    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  const handlePositionSuccess = useCallback((pos) => {
    const coords = {
      lat: pos.coords.latitude,
      lon: pos.coords.longitude,
      accuracy: pos.coords.accuracy,
      speed: pos.coords.speed,
      heading: pos.coords.heading,
      timestamp: pos.timestamp || Date.now(),
    };
    setPosition(coords);
    setPermissionState('granted');
    if (coords.accuracy > MAX_USABLE_ACCURACY_METERS) {
      setGpsError({
        code: 'POOR_ACCURACY',
        message: `GPS accuracy is currently weak (~${Math.round(coords.accuracy)} m). Move to an open area for better accuracy.`,
      });
    } else {
      setGpsError(null);
    }
    return coords;
  }, []);

  const handlePositionError = useCallback((err) => {
    if (!err) return;
    if (err.code === 1) {
      setPermissionState('denied');
      setGpsError({
        code: 'PERMISSION_DENIED',
        message: 'Location permission was denied. Enable location access in your browser site settings to share or detect GPS.',
      });
    } else if (err.code === 2) {
      setPermissionState('unavailable');
      setGpsError({
        code: 'POSITION_UNAVAILABLE',
        message: 'GPS signal is currently unavailable. Check device location services.',
      });
    } else if (err.code === 3) {
      setGpsError({
        code: 'TIMEOUT',
        message: 'GPS location request timed out. Please try again.',
      });
    } else {
      setGpsError({
        code: 'UNKNOWN',
        message: err.message || 'Unable to retrieve GPS location.',
      });
    }
  }, []);

  const requestCurrentLocation = useCallback(() => {
    return new Promise((resolve, reject) => {
      if (typeof navigator === 'undefined' || !navigator.geolocation) {
        const errorObj = {
          code: 'UNSUPPORTED',
          message: 'Geolocation is not supported in this browser or requires HTTPS.',
        };
        setPermissionState('unsupported');
        setGpsError(errorObj);
        reject(errorObj);
        return;
      }

      navigator.geolocation.getCurrentPosition(
        (pos) => {
          const coords = handlePositionSuccess(pos);
          resolve(coords);
        },
        (err) => {
          handlePositionError(err);
          reject(err);
        },
        {
          enableHighAccuracy: true,
          timeout: 12000,
          maximumAge: 5000,
        }
      );
    });
  }, [handlePositionSuccess, handlePositionError]);

  const startWatching = useCallback(
    (onUpdate) => {
      if (typeof navigator === 'undefined' || !navigator.geolocation) {
        setPermissionState('unsupported');
        return;
      }
      if (watchIdRef.current !== null) {
        navigator.geolocation.clearWatch(watchIdRef.current);
      }
      setIsWatching(true);
      watchIdRef.current = navigator.geolocation.watchPosition(
        (pos) => {
          const coords = handlePositionSuccess(pos);
          if (onUpdate) onUpdate(coords);
        },
        (err) => {
          handlePositionError(err);
        },
        {
          enableHighAccuracy: true,
          timeout: 15000,
          maximumAge: 3000,
        }
      );
    },
    [handlePositionSuccess, handlePositionError]
  );

  const stopWatching = useCallback(() => {
    if (watchIdRef.current !== null && typeof navigator !== 'undefined' && navigator.geolocation) {
      navigator.geolocation.clearWatch(watchIdRef.current);
      watchIdRef.current = null;
    }
    setIsWatching(false);
  }, []);

  useEffect(() => {
    return () => {
      if (watchIdRef.current !== null && typeof navigator !== 'undefined' && navigator.geolocation) {
        navigator.geolocation.clearWatch(watchIdRef.current);
      }
    };
  }, []);

  const isGpsUsable =
    Boolean(position) &&
    permissionState === 'granted' &&
    (position.accuracy == null || position.accuracy <= MAX_USABLE_ACCURACY_METERS);

  return (
    <LocationContext.Provider
      value={{
        permissionState,
        position,
        gpsError,
        isOnline,
        isWatching,
        isGpsUsable,
        requestCurrentLocation,
        startWatching,
        stopWatching,
      }}
    >
      {children}
    </LocationContext.Provider>
  );
}
