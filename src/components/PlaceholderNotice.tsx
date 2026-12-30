import { Box, Paper, SxProps, Theme, Typography } from "@mui/material";
import type { ReactNode } from "react";
import useLanguage from "../hooks/useTranslation";

export type PlaceholderCopy = Record<
  "zh" | "zh-hans" | "en",
  { title: string; paragraphs: string[] }
>;

// Neutral placeholder for pages whose final copy the owner has not
// published yet (privacy / terms / support). Follows the current
// UI language; makes no legal promises on the owner's behalf.
const PlaceholderNotice = ({
  copy,
  children,
}: {
  copy: PlaceholderCopy;
  children?: ReactNode;
}) => {
  const language = useLanguage();
  const { title, paragraphs } = copy[language] ?? copy.zh;

  return (
    <Box sx={rootSx}>
      <Paper elevation={0} sx={cardSx}>
        <Typography variant="h6" sx={{ mb: 1.5 }}>
          {title}
        </Typography>
        {paragraphs.map((paragraph) => (
          <Typography key={paragraph} variant="body1" sx={bodySx}>
            {paragraph}
          </Typography>
        ))}
        {children}
      </Paper>
    </Box>
  );
};

export default PlaceholderNotice;

const rootSx: SxProps<Theme> = {
  flex: 1,
  overflow: "auto",
  p: 2,
};

const cardSx: SxProps<Theme> = {
  borderRadius: "18px",
  p: 2.5,
  boxShadow: (theme) =>
    theme.palette.mode === "dark"
      ? "0 1px 4px rgba(0, 0, 0, 0.4)"
      : "0 1px 4px rgba(28, 30, 33, 0.06)",
};

const bodySx: SxProps<Theme> = {
  color: "text.secondary",
  lineHeight: 1.8,
  mb: 1.5,
  "&:last-of-type": { mb: 0 },
};
