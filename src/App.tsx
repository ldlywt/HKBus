import React, { useEffect } from "react";
import createCache from "@emotion/cache";
import { CacheProvider } from "@emotion/react";
import { PaletteMode, type SnackbarProps } from "@mui/material";
import {
  StyledEngineProvider,
  ThemeProvider,
  createTheme,
  type Theme,
} from "@mui/material/styles";
import { useContext, useMemo } from "react";
import {
  Navigate,
  Route,
  BrowserRouter as Router,
  Routes,
} from "react-router-dom";
import "./App.css";
import AppContext from "./context/AppContext";
import { SearchContextProvider } from "./SearchContext";
import Root from "./components/layout/Root";
import RedirectPage from "./pages/RedirectPagePage";
import reportWebVitals, { sendToGoogleAnalytics } from "./reportWebVitals";
import useLanguage from "./hooks/useTranslation";
import StopEtaListPage from "./pages/StopEtaListPage";
import AppUpdatePrompt from "./components/layout/AppUpdatePrompt";

const HomePage = React.lazy(() => import("./pages/HomePage"));
const RouteEtaPage = React.lazy(() => import("./pages/RouteEtaPage"));
const BookmarkedStopPage = React.lazy(
  () => import("./pages/BookmarkedStopPage")
);
const RouteBoardPage = React.lazy(() => import("./pages/RouteBoardPage"));
const RouteSearchPage = React.lazy(() => import("./pages/RouteSearchPage"));
const NoticePage = React.lazy(() => import("./pages/NoticePage"));
const SettingsPage = React.lazy(() => import("./pages/SettingsPage"));
const EmotionPage = React.lazy(() => import("./pages/EmotionPage"));
const PrivacyPolicyPage = React.lazy(() => import("./pages/PrivacyPolicyPage"));
const TermsAndConditionsPage = React.lazy(
  () => import("./pages/TermsAndConditionsPage")
);
const SupportPage = React.lazy(() => import("./pages/SupportPage"));
const DataImportPage = React.lazy(() => import("./pages/DataImportPage"));
const DataExportPage = React.lazy(() => import("./pages/DataExportPage"));

const App = () => {
  const { analytics, colorMode, fontSize, themeColor } = useContext(AppContext);
  const language = useLanguage();

  const theme = useMemo(() => {
    return createTheme(
      getThemeTokens(colorMode, fontSize, themeColor ?? "#F2762E")
    );
  }, [colorMode, fontSize, themeColor]);

  useEffect(() => {
    // If you want to start measuring performance in your app, pass a function
    // to log results (for example: reportWebVitals(console.log))
    // or send to an analytics endpoint. Learn more: https://bit.ly/CRA-vitals
    if (analytics) reportWebVitals(sendToGoogleAnalytics);
  }, [analytics]);

  return (
    <StyledEngineProvider injectFirst>
      <ThemeProvider theme={theme}>
        <CacheProvider value={emotionCache}>
          <SearchContextProvider>
            <Router>
              <Routes>
                <Route path="/" element={<Navigate to={`/${language}`} />} />
                <Route path="/:lang" element={<Root />}>
                  <Route
                    path={`collections/:collectionName`}
                    element={<HomePage />}
                  />
                  <Route
                    path={`route/:id/:panel?`}
                    element={<RouteEtaPage />}
                  />
                  <Route path={`stop/:stopId`} element={<StopEtaListPage />} />
                  <Route path={`settings`} element={<SettingsPage />} />
                  <Route path={"notice"} element={<NoticePage />} />
                  <Route path={`import/:data?`} element={<DataImportPage />} />
                  <Route path={`export`} element={<DataExportPage />} />
                  <Route path={`board`} element={<RouteBoardPage />} />
                  <Route path={`stops`} element={<BookmarkedStopPage />} />
                  <Route path={`search`} element={<RouteSearchPage />} />
                  <Route path="emotion/:tab?" element={<EmotionPage />} />
                  <Route path={`privacy`} element={<PrivacyPolicyPage />} />
                  <Route path={`terms`} element={<TermsAndConditionsPage />} />
                  <Route path={`support`} element={<SupportPage />} />
                  <Route
                    path={"patreon"}
                    element={
                      <RedirectPage url="https://www.patreon.com/hkbus" />
                    }
                  />
                  <Route path={``} element={<HomePage />} />
                </Route>
                <Route
                  path="/android"
                  element={
                    <RedirectPage url="https://play.google.com/store/apps/details?id=app.hkbus" />
                  }
                />
                <Route
                  path="/ios"
                  element={
                    <RedirectPage url="https://apps.apple.com/hk/app/hkbus-app-%E5%B7%B4%E5%A3%AB%E5%88%B0%E7%AB%99%E9%A0%90%E5%A0%B1/id1612184906" />
                  }
                />
                <Route
                  path="/wear"
                  element={
                    <RedirectPage url="https://play.google.com/store/apps/details?id=com.loohp.hkbuseta" />
                  }
                />
                <Route
                  path="/watch"
                  element={
                    <RedirectPage url="https://apps.apple.com/us/app/hk-bus-eta-watchos/id6475241017" />
                  }
                />
                <Route
                  path="/telegram"
                  element={
                    <RedirectPage url="https://t.me/+T245uB32DeNlNjJl" />
                  }
                />
                <Route
                  path="/instagram"
                  element={
                    <RedirectPage url="https://instagram.com/hkbus.app" />
                  }
                />
                <Route
                  path="/source-code"
                  element={
                    <RedirectPage url="https://github.com/hkbus/hk-independent-bus-eta/" />
                  }
                />
                <Route
                  path="/faq"
                  element={
                    <RedirectPage url="https://github.com/hkbus/hk-independent-bus-eta/wiki/%E5%B8%B8%E8%A6%8B%E5%95%8F%E9%A1%8C-FAQ" />
                  }
                />
              </Routes>
            </Router>
            <AppUpdatePrompt />
          </SearchContextProvider>
        </CacheProvider>
      </ThemeProvider>
    </StyledEngineProvider>
  );
};

export default App;

const emotionCache = createCache({
  key: "hkbus",
  speedy: !(import.meta.env.DEV || navigator.userAgent === "prerendering"),
});

declare module "@mui/material/styles" {
  interface TypeBackground {
    contrast: string;
  }
}

// Android WebView misreports env(); hkbus-app injects --rn-safe-area-inset-bottom instead.
const SAFE_AREA_INSET_BOTTOM =
  "var(--rn-safe-area-inset-bottom, env(safe-area-inset-bottom, 0px))";

// IdeaMemo-style design tokens: light grey background, white cards,
// warm-orange accent by default, soft shadows, system default font.
const getThemeTokens = (
  mode: PaletteMode,
  fontSize: number,
  accent: string
) => {
  const dark = mode === "dark";
  const soft = dark ? "rgba(255, 255, 255, 0.08)" : `${accent}1A`;
  return {
    typography: {
      // No custom fontFamily: inherit the system default font.
      h6: {
        fontWeight: 700,
      },
      fontSize,
    },
    shape: {
      borderRadius: 14,
    },
    avatar: {
      default: {
        color: accent,
      },
    },
    palette: {
      mode,
      primary: {
        main: accent,
        contrastText: "#FFFFFF",
      },
      secondary: {
        main: dark ? "#F2F3F5" : "#1C1E21",
      },
      warning: {
        // highlighted ETA text follows the accent colour
        main: accent,
      },
      background: {
        default: dark ? "#17181A" : "#F2F3F5",
        paper: dark ? "#232527" : "#FFFFFF",
        contrast: soft,
      },
      text: {
        primary: dark ? "#F2F3F5" : "#1C1E21",
        secondary: dark ? "#9AA0A8" : "#8A8F98",
      },
      divider: dark ? "#303336" : "#ECEEF0",
      action: {
        selected: soft,
        hover: dark ? "rgba(255, 255, 255, 0.05)" : "rgba(0, 0, 0, 0.03)",
      },
    },
    components: {
      MuiCssBaseline: {
        styleOverrides: {
          body: {
            backgroundColor: dark ? "#17181A" : "#F2F3F5",
            scrollbarColor: dark ? "#3f3f3f" : "#c9ccd1",
            scrollbarWidth: "thin",
          },
        },
      },
      MuiPaper: {
        styleOverrides: {
          root: {
            backgroundImage: "none",
          },
          rounded: {
            borderRadius: 18,
          },
          elevation1: {
            boxShadow: dark
              ? "0 1px 4px rgba(0, 0, 0, 0.4)"
              : "0 1px 4px rgba(28, 30, 33, 0.06)",
          },
        },
      },
      MuiCard: {
        styleOverrides: {
          root: {
            borderRadius: 18,
            boxShadow: dark
              ? "0 1px 4px rgba(0, 0, 0, 0.4)"
              : "0 1px 4px rgba(28, 30, 33, 0.06)",
          },
        },
      },
      MuiButton: {
        styleOverrides: {
          root: {
            borderRadius: 12,
            textTransform: "none" as const,
            boxShadow: "none",
          },
        },
      },
      MuiChip: {
        styleOverrides: {
          root: {
            borderRadius: 999,
          },
        },
      },
      MuiAvatar: {
        styleOverrides: {
          root: {
            backgroundColor: soft,
            color: accent,
          },
        },
      },
      MuiDialog: {
        styleOverrides: {
          paper: {
            borderRadius: 20,
          },
        },
      },
      MuiOutlinedInput: {
        styleOverrides: {
          root: {
            borderRadius: 14,
            backgroundColor: dark ? "#232527" : "#FFFFFF",
          },
        },
      },
      MuiBottomNavigation: {
        styleOverrides: {
          root: {
            backgroundColor: dark ? "#232527" : "#FFFFFF",
            borderTop: `1px solid ${dark ? "#303336" : "#ECEEF0"}`,
          },
        },
      },
      MuiBottomNavigationAction: {
        styleOverrides: {
          root: {
            color: dark ? "#9AA0A8" : "#8A8F98",
            minWidth: 0,
            "&.Mui-selected": {
              color: accent,
            },
          },
          label: {
            fontSize: "0.6875rem",
            "&.Mui-selected": {
              fontSize: "0.6875rem",
              fontWeight: 700,
            },
          },
        },
      },
      MuiTab: {
        styleOverrides: {
          root: {
            textTransform: "none" as const,
            "&.Mui-selected": {
              color: accent,
              fontWeight: 700,
            },
          },
        },
      },
      MuiTabs: {
        styleOverrides: {
          indicator: {
            backgroundColor: accent,
            height: 3,
            borderRadius: 999,
          },
        },
      },
      MuiAccordion: {
        styleOverrides: {
          root: {
            borderRadius: 16,
            boxShadow: "none",
            "&:before": {
              display: "none",
            },
          },
        },
      },
      MuiListItemButton: {
        styleOverrides: {
          root: {
            borderRadius: 14,
          },
        },
      },
      MuiSnackbar: {
        styleOverrides: {
          root: ({
            ownerState,
            theme,
          }: {
            ownerState: SnackbarProps;
            theme: Theme;
          }) =>
            ownerState.anchorOrigin?.vertical === "bottom"
              ? {
                  bottom: `calc(8px + ${SAFE_AREA_INSET_BOTTOM})`,
                  [theme.breakpoints.up("sm")]: {
                    bottom: `calc(24px + ${SAFE_AREA_INSET_BOTTOM})`,
                  },
                }
              : {},
        },
      },
    },
  };
};
