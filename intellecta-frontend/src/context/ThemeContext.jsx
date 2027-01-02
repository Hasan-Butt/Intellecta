import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import api from '../services/api';
import { getUserId } from '../utils/auth';

/** Every theme, with the colour a phone gives its address bar. Light is the default. */
export const THEMES = { light: '#F9F9FF', dark: '#121118', playful: '#FFF9F0' };

const THEME_KEY = 'intellecta_theme';
// The account whose choice THEME_KEY holds, so the next person on this browser does not inherit it.
const OWNER_KEY = 'intellecta_theme_user';

const isTheme = (theme) => Object.keys(THEMES).includes(theme);

const ThemeContext = createContext({
  theme: 'light',
  isDark: false,
  setTheme: () => Promise.resolve(),
  toggleTheme: () => {},
  applyAccountTheme: () => {},
});

const read = (key) => {
  try {
    return localStorage.getItem(key);
  } catch (e) {
    console.warn('Failed to read theme from localStorage', e);
    return null;
  }
};

const write = (key, value) => {
  try {
    localStorage.setItem(key, value);
  } catch (e) {
    console.warn('Failed to save theme to localStorage', e);
  }
};

// Light unless the user picked another theme. The device's dark mode is deliberately ignored.
// public/index.html applies the same rule before React loads; keep the two in step.
const readSavedTheme = () => {
  const saved = read(THEME_KEY);
  return isTheme(saved) ? saved : 'light';
};

const saveToAccount = async (theme) => {
  const userId = getUserId();
  if (!userId) return;
  write(OWNER_KEY, userId);
  await api.put(`/users/${userId}/profile`, { theme });
};

export const ThemeProvider = ({ children }) => {
  const [theme, setThemeState] = useState(readSavedTheme);
  const current = useRef(theme);

  const isDark = theme === 'dark';

  const show = useCallback((next) => {
    current.current = next;
    setThemeState(next);
  }, []);

  useEffect(() => {
    for (const element of [document.documentElement, document.body]) {
      element.classList.toggle('dark', theme === 'dark');
      element.classList.toggle('playful', theme === 'playful');
      element.setAttribute('data-theme', theme);
    }

    // Update meta theme-color for mobile address bars
    document.querySelector('meta[name="theme-color"]')?.setAttribute('content', THEMES[theme]);

    write(THEME_KEY, theme);

    // Dispatch window event so non-React scripts or external listeners can react
    window.dispatchEvent(new CustomEvent('intellecta_theme_changed', { detail: { theme } }));
  }, [theme]);

  /** Switches at once. The promise rejects if a signed-in user's choice could not be saved to their account. */
  const setTheme = useCallback((next) => {
    if (!isTheme(next)) return Promise.resolve();
    show(next);
    return saveToAccount(next);
  }, [show]);

  const toggleTheme = useCallback(() => {
    setTheme(current.current === 'dark' ? 'light' : 'dark')
      .catch((e) => console.error('Failed to save theme', e));
  }, [setTheme]);

  /** Called once the server has confirmed who is signed in. */
  const applyAccountTheme = useCallback((userId, saved) => {
    const owner = read(OWNER_KEY);
    if (isTheme(saved)) {
      show(saved);
    } else if (owner && owner !== String(userId)) {
      show('light');
    } else if (current.current !== 'light') {
      // Chosen on this browser before themes were saved to accounts: keep it.
      saveToAccount(current.current).catch((e) => console.error('Failed to save theme', e));
    }
    write(OWNER_KEY, String(userId));
  }, [show]);

  return (
    <ThemeContext.Provider value={{ theme, isDark, setTheme, toggleTheme, applyAccountTheme }}>
      {children}
    </ThemeContext.Provider>
  );
};

export const useTheme = () => {
  const context = useContext(ThemeContext);
  if (!context) {
    throw new Error('useTheme must be used within a ThemeProvider');
  }
  return context;
};

export default ThemeContext;
