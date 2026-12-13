const API = 'https://st3wqbtin7.execute-api.us-east-1.amazonaws.com/desarrollo';
const FRONTEND = 'https://n27vhcx1n0.execute-api.us-east-1.amazonaws.com/desarrollo/';
const MENSAJERIA = 'http://100.60.121.105';

export const environment = {
  production: true,
  authBypass: false,

  azureClientId: 'bcb83cb2-3d6f-4715-b3e7-204237e6f53d',
  azureTenantId: '9150f81f-b0fc-436d-998d-dcb5cf883d2e',
  azureApiScope: 'api://bcb83cb2-3d6f-4715-b3e7-204237e6f53d/write-read',
  redirectUri: FRONTEND,

  apiProductosUrl: `${API}/productos`,
  apiIdentidadUrl: `${API}/usuarios`,
  apiCarritoUrl: API,
  apiPagosUrl: API,
  apiMonitoreoUrl: API,
  apiWsUrl: 'ws://localhost:8086/ws-metricas',

  rabbitUiUrl: `${MENSAJERIA}:15672`,
  kafkaUiUrl: `${MENSAJERIA}:8088`
};
