const SENSITIVE_QUERY_KEYS =
  /([?&](?:api_key|apikey|token|access_token|auth|key|password|secret|sig|signature)=)[^&\s]+/gi;
const BEARER_REGEX = /(Bearer\s+)[A-Za-z0-9._-]+/gi;
const URL_WITH_TOKEN_PATH = /(https?:\/\/[^/\s]+\/)([A-Za-z0-9_-]{24,})(\/.*)/g;

export const LogRedactor = {
  redact(raw: string): string {
    return raw
      .replace(SENSITIVE_QUERY_KEYS, '$1[REDACTED]')
      .replace(BEARER_REGEX, '$1[REDACTED]')
      .replace(URL_WITH_TOKEN_PATH, (full, prefix: string, _seg: string, rest: string) => {
        if (/manifest\.json/i.test(rest) || /\/stream\//i.test(rest)) {
          return `${prefix}[REDACTED_CONFIG]${rest}`;
        }
        return full;
      });
  },
};
