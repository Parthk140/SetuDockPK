const wsProtocol = typeof window !== 'undefined' && window.location.protocol === 'https:' ? 'wss' : 'ws';
const wsHost = typeof window !== 'undefined' ? window.location.host : 'localhost';

export const environment = {
  production: false,
  apiUrl: '/api',
  wsUrl: `${wsProtocol}://${wsHost}/ws`
};
