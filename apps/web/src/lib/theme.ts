export const ThemePreference = {
  SYSTEM: "system",
  LIGHT: "light",
  DARK: "dark",
} as const;
export type ThemePreference = (typeof ThemePreference)[keyof typeof ThemePreference];

export const THEME_STORAGE_KEY = "razao-theme";

/** Roda no <head>, antes da primeira pintura: sem isso a página pisca no tema do sistema. */
export const themeScript = `(function(){try{var t=localStorage.getItem("${THEME_STORAGE_KEY}");if(t==="${ThemePreference.LIGHT}"||t==="${ThemePreference.DARK}")document.documentElement.dataset.theme=t}catch(e){}})()`;
