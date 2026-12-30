import { SxProps, Theme, Typography } from "@mui/material";
import { useMemo } from "react";

interface RouteNoProps {
  routeNo: string;
  component?: any;
  align?: "right" | "left" | "inherit" | "center" | "justify";
  fontSize?: string;
}

const RouteNo = ({ routeNo, component, align, fontSize }: RouteNoProps) => {
  // Suffix Examples: 962X=> X, 44A1 => A1, 25MS => MS, AEL => "", NA29 => ""
  let splitIdx = routeNo.length;
  for (let i = 1; i < routeNo.length; ++i) {
    if (
      "0" <= routeNo[i - 1] &&
      routeNo[i - 1] <= "9" &&
      "A" <= routeNo[i] &&
      routeNo[i] <= "Z"
    ) {
      splitIdx = i;
      break;
    }
  }
  const prefix = routeNo.slice(0, splitIdx);
  const suffix = routeNo.slice(splitIdx);

  const sx = useMemo(() => rootSx(fontSize), [fontSize]);

  return (
    <Typography
      component={component || "h2"}
      align={align}
      variant="caption"
      color="textPrimary"
      sx={sx}
    >
      <span>{prefix}</span>
      <span>{suffix}</span>
    </Typography>
  );
};

export default RouteNo;

const rootSx = (fontSize?: string): SxProps<Theme> => {
  return {
    lineHeight: "normal",
    display: "inline-block",
    backgroundColor: (theme: Theme) => theme.palette.background.contrast,
    color: (theme: Theme) => theme.palette.primary.main,
    borderRadius: "12px",
    padding: "4px 10px",
    fontWeight: 800,
    textAlign: "center",
    "& > span:nth-of-type(1)": {
      fontSize: fontSize || "1.5em",
    },
    "& > span:nth-of-type(2)": {
      fontSize: "1.15em",
    },
    whiteSpace: "nowrap",
  };
};
