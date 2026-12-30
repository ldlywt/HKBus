import { Link, Typography } from "@mui/material";
import PlaceholderNotice, {
  type PlaceholderCopy,
} from "../components/PlaceholderNotice";
import useLanguage from "../hooks/useTranslation";

const copy: PlaceholderCopy = {
  "zh-hans": {
    title: "协助与支持",
    paragraphs: [
      "本页内容待补充，联系方式待公布。",
      "本应用基于开源项目 hk-independent-bus-eta 二次开发，遵循 GPL-3.0 协议；到站与路线数据来自公开数据来源。",
    ],
  },
  zh: {
    title: "協助與支援",
    paragraphs: [
      "本頁內容待補充，聯絡方式待公布。",
      "本應用基於開源項目 hk-independent-bus-eta 二次開發，遵循 GPL-3.0 協議；到站與路線數據來自公開數據來源。",
    ],
  },
  en: {
    title: "Support",
    paragraphs: [
      "This page is a placeholder. Contact details to be announced.",
      "This app is a derivative work of the open-source project hk-independent-bus-eta, licensed under GPL-3.0. Arrival and route data come from public data sources.",
    ],
  },
};

const issueLinkText = {
  "zh-hans": "如需反馈问题，可先通过源码仓库的 Issues 提交。",
  zh: "如需回報問題，可先透過源碼倉庫的 Issues 提交。",
  en: "To report an issue, you can use the Issues page of the source repository for now.",
};

const Support = () => {
  const language = useLanguage();
  return (
    <PlaceholderNotice copy={copy}>
      <Typography variant="body1" sx={{ lineHeight: 1.8, mt: 1.5 }}>
        <Link
          href="https://github.com/ldlywt/hk-independent-bus-eta/issues"
          target="_blank"
          rel="noopener noreferrer"
        >
          {issueLinkText[language] ?? issueLinkText.zh}
        </Link>
      </Typography>
    </PlaceholderNotice>
  );
};

export default Support;
