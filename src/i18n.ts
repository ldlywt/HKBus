import i18n from "i18next";
import { initReactI18next } from "react-i18next";
import resources from "./i18n/translation";
import type { Language } from "./data";

const LANGUAGES: Language[] = ["zh", "zh-hans", "en"];

const getSavedLang = (): Language | undefined => {
  const savedLang = localStorage.getItem("lang");
  return LANGUAGES.includes(savedLang as Language)
    ? (savedLang as Language)
    : undefined;
};

const getPathLang = (): Language => {
  const path = window.location.pathname;
  if (path.startsWith("/zh-hans")) return "zh-hans";
  if (path.startsWith("/en")) return "en";
  return "zh";
};

const DEFAULT_LANG = getSavedLang() ?? getPathLang();

i18n.use(initReactI18next).init({
  resources,
  supportedLngs: LANGUAGES,
  fallbackLng: "zh",
  lowerCaseLng: true,
  lng: DEFAULT_LANG,
  nsSeparator: false,
  keySeparator: false,
  debug: false,
  interpolation: {
    escapeValue: false,
  },
});

export default i18n;
