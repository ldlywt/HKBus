import {
  Box,
  Dialog,
  DialogContent,
  DialogTitle,
  Divider,
  SxProps,
  Theme,
  Typography,
} from "@mui/material";
import { useTranslation } from "react-i18next";
import { IosShare, MoreVert } from "@mui/icons-material";

interface InstallDialogProps {
  open: boolean;
  handleClose: () => void;
}

const InstallDialog = ({ open, handleClose }: InstallDialogProps) => {
  const { t } = useTranslation();

  return (
    <Dialog open={open} onClose={handleClose} PaperProps={{ sx: dialogSx }}>
      <DialogTitle sx={titleSx}>{t("安裝步驟")}</DialogTitle>
      <DialogContent>
        <Box sx={sectionSx}>
          <Typography variant="h5">iOS:</Typography>
          <br />
          <Typography variant="body1">1. {t("用 Safari 開")}</Typography>
          <Typography variant="body1" style={{ display: "inline" }}>
            2. {t("分享")}
            <IosShare />
          </Typography>
          <Typography variant="body1">3. {t("加至主畫面")}</Typography>
        </Box>
        <Divider />
        <Box sx={sectionSx}>
          <Typography variant="h5">Android:</Typography>
          <br />
          <Typography variant="body1">1. {t("用 Chrome 開")}</Typography>
          <Typography variant="body1" style={{ display: "inline" }}>
            2. {t("右上選項")}
          </Typography>
          <MoreVert />
          <Typography variant="body1">
            3. {t("新增至主畫面 / 安裝應用程式")}
          </Typography>
        </Box>
      </DialogContent>
    </Dialog>
  );
};

const dialogSx: SxProps<Theme> = {
  width: "100%",
  height: "fit-content",
  display: "flex",
  flexDirection: "column",
  justifyContent: "space-between",
};

const titleSx: SxProps<Theme> = {
  backgroundColor: (theme) => theme.palette.background.default,
  color: (theme) => theme.palette.primary.main,
};

const sectionSx: SxProps<Theme> = {
  padding: "10px 0px",
};

export default InstallDialog;
