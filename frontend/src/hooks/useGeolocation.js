import { useContext } from 'react';
import { LocationContext } from '../context/LocationContext';

export function useGeolocation() {
  const ctx = useContext(LocationContext);
  if (!ctx) {
    throw new Error('useGeolocation must be used inside LocationProvider');
  }
  return ctx;
}
