import React, { useCallback, useContext, useMemo } from "react";
import {
  BottomNavigation,
  BottomNavigationAction,
  SxProps,
  Theme,
} from "@mui/material";
import HomeIcon from "@mui/icons-material/HomeOutlined";
import SearchIcon from "@mui/icons-material/Search";
import NearMeIcon from "@mui/icons-material/NearMeOutlined";
import PlaceIcon from "@mui/icons-material/PlaceOutlined";
import SettingsIcon from "@mui/icons-material/SettingsOutlined";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import AppContext from "../../context/AppContext";
import { vibrate } from "../../utils";
import useLanguage from "../../hooks/useTranslation";

const Footer = () => {
  const { t } = useTranslation();
  const language = useLanguage();
  const location = useLocation();
  const { vibrateDuration } = useContext(AppContext);

  const navigate = useNavigate();
  const handleClick = useCallback(
    (link: string, e: React.MouseEvent<HTMLAnchorElement>) => {
      e.preventDefault();
      vibrate(vibrateDuration);
      setTimeout(() => navigate(link), 0);
    },
    [vibrateDuration, navigate]
  );

  return useMemo(
    () => (
      <BottomNavigation
        value={location.pathname.replace(/(.*)\/[0-9]*?$/, "$1")}
        showLabels={true}
        sx={rootSx}
      >
        <BottomNavigationAction
          label={t("首頁")}
          component={Link}
          to={`/${language}`}
          onClick={(e) => handleClick(`/${language}`, e)}
          value={`/${language}`}
          icon={<HomeIcon />}
        />
        <BottomNavigationAction
          label={t("搜尋")}
          component={Link}
          to={`/${language}/board`}
          onClick={(e) => handleClick(`/${language}/board`, e)}
          value={`/${language}/board`}
          icon={<SearchIcon />}
        />
        <BottomNavigationAction
          label={t("車站")}
          component={Link}
          to={`/${language}/stops`}
          onClick={(e) => handleClick(`/${language}/stops`, e)}
          value={`/${language}/stops`}
          icon={<PlaceIcon />}
        />
        <BottomNavigationAction
          label={t("規劃")}
          component={Link}
          to={`/${language}/search`}
          onClick={(e: React.MouseEvent<HTMLAnchorElement>) =>
            handleClick(`/${language}/search`, e)
          }
          value={`/${language}/search`}
          icon={<NearMeIcon />}
        />
        <BottomNavigationAction
          label={t("設定")}
          component={Link}
          to={`/${language}/settings`}
          onClick={(e: React.MouseEvent<HTMLAnchorElement>) =>
            handleClick(`/${language}/settings`, e)
          }
          value={`/${language}/settings`}
          icon={<SettingsIcon />}
        />
      </BottomNavigation>
    ),
    [location.pathname, language, t, handleClick]
  );
};

export default Footer;

const rootSx: SxProps<Theme> = {
  bottom: "0",
  height: "initial",
  "& .MuiBottomNavigationAction-root": {
    width: "20%",
    padding: "6px 0 4px",
    minWidth: 0,
  },
};
