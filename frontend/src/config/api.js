// Derive API base URL
// 1) Prefer explicit env (REACT_APP_API_URL)
// 2) Otherwise use the current page origin
const deriveDefaultApiBaseUrl = () => {
  return window.location.origin;
};

export const BASE_API_URL =
  process.env.REACT_APP_API_URL && process.env.REACT_APP_API_URL.trim() !== ""
    ? process.env.REACT_APP_API_URL
    : deriveDefaultApiBaseUrl();

