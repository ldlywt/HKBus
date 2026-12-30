import { useContext } from "react";
import { Box, Divider, Paper, SxProps, Theme, Typography } from "@mui/material";
import RouteNo from "../route-board/RouteNo";
import { toProperCase } from "../../utils";
import { useTranslation } from "react-i18next";
import ReverseButton from "./ReverseButton";
import TimetableButton from "./TimeTableButton";
import RouteStarButton from "./RouteStarButton";
import useLanguage from "../../hooks/useTranslation";
import DbContext from "../../context/DbContext";
import { localize } from "../../i18n/zhHans";

interface RouteHeaderProps {
  routeId: string;
  stopId: string;
}

const RouteHeader = ({ routeId, stopId }: RouteHeaderProps) => {
  const { t } = useTranslation();
  const language = useLanguage();
  const {
    db: { routeList },
  } = useContext(DbContext);
  const { route, orig, dest, nlbId } = routeList[routeId];

  return (
    <Paper id="route-eta-header" sx={PaperSx} elevation={0}>
      <ReverseButton routeId={routeId} stopId={stopId} />
      <Box sx={centerColumnSx}>
        <Box sx={routeNoRowSx}>
          <RouteNo routeNo={t(route)} component="h1" align="center" />
          <RouteStarButton routeId={routeId} />
        </Box>
        <Typography component="h2" variant="caption" align="center">
          {t("往")} {toProperCase(localize(dest, language))}{" "}
          {nlbId ? t("由") + " " + toProperCase(localize(orig, language)) : ""}
        </Typography>
      </Box>
      <Box sx={rightColumnSx}>
        <Divider orientation="vertical" flexItem />
        <TimetableButton routeId={routeId} stopId={stopId} />
      </Box>
    </Paper>
  );
};

export default RouteHeader;

const PaperSx: SxProps<Theme> = {
  display: "flex",
  alignItems: "stretch",
  textAlign: "center",
  backgroundColor: (theme) => theme.palette.background.paper,
  borderRadius: "20px",
  margin: "12px 16px 0",
  padding: "12px 8px",
  boxShadow: (theme) =>
    theme.palette.mode === "dark"
      ? "0 1px 4px rgba(0, 0, 0, 0.4)"
      : "0 1px 4px rgba(28, 30, 33, 0.06)",
};

const centerColumnSx: SxProps<Theme> = {
  flex: 1,
  position: "relative",
  display: "flex",
  flexDirection: "column",
  alignItems: "center",
  justifyContent: "center",
  minWidth: 0,
};

const routeNoRowSx: SxProps<Theme> = {
  display: "flex",
  alignItems: "center",
  justifyContent: "center",
  width: "100%",
};

const rightColumnSx: SxProps<Theme> = {
  display: "flex",
  alignItems: "center",
  flexShrink: 0,
};
