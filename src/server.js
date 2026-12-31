import http from 'node:http';
import path from 'node:path';
import express from 'express';
import pino from 'pino';
import { Server as SocketIOServer } from 'socket.io';
import { config, ensureDirectories } from './config.js';
import {
  apiRateLimiter,
  createCorsMiddleware,
  createHelmetMiddleware,
  socketAuthMiddleware,
} from './middleware/security.js';
import { SessionManager } from './services/sessionManager.js';
import { createApiRouter } from './routes/api.js';

ensureDirectories();

const logger = pino({
  level: config.logLevel,
  formatters: {
    level: (label) => ({ level: label }),
  },
});

const app = express();
const server = http.createServer(app);

const io = new SocketIOServer(server, {
  cors: {
    origin: config.corsOrigins,
    methods: ['GET', 'POST'],
  },
  pingInterval: 25000,
  pingTimeout: 20000,
});

io.use(socketAuthMiddleware);

const sessionManager = new SessionManager(io, logger);

app.disable('x-powered-by');
app.set('trust proxy', 1);

app.use(createHelmetMiddleware());
app.use(createCorsMiddleware());
app.use(express.json({ limit: '1mb' }));

// API routes
app.use('/api', apiRateLimiter, createApiRouter(sessionManager));

// Serve static PWA frontend
app.use(
  express.static(config.publicDir, {
    etag: true,
    maxAge: config.nodeEnv === 'production' ? '1h' : 0,
    setHeaders(res, filePath) {
      if (filePath.endsWith('sw.js') || filePath.endsWith('index.html')) {
        res.setHeader('Cache-Control', 'no-cache');
      }
    },
  })
);

// SPA fallback for client-side navigation
app.get('*', (req, res, next) => {
  if (req.path.startsWith('/api/') || req.path.startsWith('/socket.io/')) {
    return next();
  }
  res.sendFile(path.join(config.publicDir, 'index.html'));
});

// Centralized error handler
app.use((err, _req, res, _next) => {
  logger.error({ err: err.message }, 'Unhandled server error');
  res.status(err.statusCode || 500).json({
    error: err.message || 'Internal server error.',
  });
});

io.on('connection', (socket) => {
  logger.debug({ socketId: socket.id }, 'Client socket connected');
  socket.emit('accounts:sync', {
    accounts: sessionManager.listAccounts(),
  });
  socket.on('disconnect', () => {
    logger.debug({ socketId: socket.id }, 'Client socket disconnected');
  });
});

async function bootstrap() {
  server.listen(config.port, config.host, () => {
    logger.info(
      {
        host: config.host,
        port: config.port,
        pinProtected: Boolean(config.accessPin),
        dataDir: config.dataDir,
      },
      `WhatsHub is running at http://localhost:${config.port}`
    );
  });

  await sessionManager.restoreAll();
}

let isShuttingDown = false;
async function gracefulShutdown(signal) {
  if (isShuttingDown) return;
  isShuttingDown = true;
  logger.info({ signal }, 'Shutting down WhatsHub gracefully');
  await sessionManager.shutdown();
  server.close(() => {
    process.exit(0);
  });
  setTimeout(() => process.exit(0), 5000).unref();
}

process.on('SIGINT', () => gracefulShutdown('SIGINT'));
process.on('SIGTERM', () => gracefulShutdown('SIGTERM'));

bootstrap().catch((err) => {
  logger.fatal({ err: err.message }, 'Failed to start WhatsHub');
  process.exit(1);
});
