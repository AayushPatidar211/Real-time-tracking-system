import { useCallback, useEffect, useState } from 'react';
import { extractErrorMessage } from '../services/api';
import { tripService } from '../services/tripService';

export function useActiveTrip() {
  const [activeTrip, setActiveTrip] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const reload = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const trip = await tripService.getActiveTrip();
      setActiveTrip(trip || null);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    reload();
  }, [reload]);

  return { activeTrip, setActiveTrip, loading, error, reload };
}
