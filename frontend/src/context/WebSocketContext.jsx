import { createContext, useEffect, useRef, useState } from 'react';
import { useAuth } from '../hooks/useAuth';
import { stompService } from '../services/stompService';

export const WebSocketContext = createContext(null);

export function WebSocketProvider({ children }) {
  const { user, loading } = useAuth();
  const [connected, setConnected] = useState(false);
  const identity = user?.id || 'guest';
  const prevIdentityRef = useRef(null);

  useEffect(() => {
    const unsubStatus = stompService.onStatusChange(setConnected);
    return () => {
      unsubStatus();
    };
  }, []);

  useEffect(() => {
    if (loading) return;
    if (prevIdentityRef.current !== null && prevIdentityRef.current !== identity) {
      stompService.disconnect();
    }
    prevIdentityRef.current = identity;
    stompService.connect();
  }, [identity, loading]);

  return (
    <WebSocketContext.Provider
      value={{
        connected,
        subscribe: (destination, cb) => stompService.subscribe(destination, cb),
        publish: (destination, body) => stompService.publish(destination, body),
        reconnect: () => {
          stompService.disconnect();
          stompService.connect();
        },
      }}
    >
      {children}
    </WebSocketContext.Provider>
  );
}
