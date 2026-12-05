import { createContext, useEffect, useState } from 'react';
import { useAuth } from '../hooks/useAuth';
import { stompService } from '../services/stompService';

export const WebSocketContext = createContext(null);

export function WebSocketProvider({ children }) {
  const { isAuthenticated } = useAuth();
  const [connected, setConnected] = useState(false);

  useEffect(() => {
    const unsubStatus = stompService.onStatusChange(setConnected);
    if (isAuthenticated) {
      stompService.connect();
    } else {
      stompService.disconnect();
    }
    return () => {
      unsubStatus();
    };
  }, [isAuthenticated]);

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
