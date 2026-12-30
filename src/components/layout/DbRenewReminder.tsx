import { useContext, useMemo } from "react";
import { Box, SxProps, Theme, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import DbContext from "../../context/DbContext";

const DbRenewReminder = () => {
  const { t } = useTranslation();

  const {
    db: { updateTime },
    renewDb,
  } = useContext(DbContext);

  const isOutdated = useMemo(
    () => Date.now() > updateTime + 28 * 24 * 3600 * 1000,
    [updateTime]
  );

  if (navigator.userAgent !== "prerendering" && isOutdated) {
    return (
      <Box sx={rootSx} onClick={renewDb}>
        <Typography>{t("db-renew-text")}</Typography>
      </Box>
    );
  } else {
    return null;
  }
};

export default DbRenewReminder;

const rootSx: SxProps<Theme> = {
  display: "flex",
  justifyContent: "center",
  flex: 1,
  p: 2,
  margin: "0 16px 10px",
  width: "auto",
  backgroundColor: (theme) => theme.palette.background.paper,
  color: (theme) => theme.palette.primary.main,
  borderRadius: "14px",
  cursor: "pointer",
};
