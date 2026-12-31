const SESSION_ID_RE = /^[a-z0-9][a-z0-9_-]{2,48}$/;

export function isValidSessionId(value) {
  return typeof value === 'string' && SESSION_ID_RE.test(value);
}

export function sanitizeSessionId(value) {
  if (typeof value !== 'string') return '';
  return value.trim().toLowerCase();
}

export function validateSessionIdParam(req, res, next) {
  const id = sanitizeSessionId(req.params.id);
  if (!isValidSessionId(id)) {
    return res.status(400).json({
      error: 'Invalid session ID format.',
    });
  }
  req.params.id = id;
  return next();
}

/**
 * Converts a user-supplied phone number or WhatsApp JID into a normalized JID.
 */
export function normalizeTargetJid(input) {
  if (typeof input !== 'string') return '';
  const trimmed = input.trim();
  if (!trimmed) return '';

  // Already a valid WhatsApp JID (user, group, lid, newsletter)
  if (trimmed.includes('@')) {
    return trimmed;
  }

  // Strip formatting characters from a phone number
  const digits = trimmed.replace(/[^\d]/g, '');
  if (digits.length < 7 || digits.length > 16) return '';
  return `${digits}@s.whatsapp.net`;
}

export function isNonEmptyText(value, maxLen = 4096) {
  return (
    typeof value === 'string' &&
    value.trim().length > 0 &&
    value.length <= maxLen
  );
}
