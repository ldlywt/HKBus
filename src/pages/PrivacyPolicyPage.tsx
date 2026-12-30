import PlaceholderNotice, {
  type PlaceholderCopy,
} from "../components/PlaceholderNotice";

const copy: PlaceholderCopy = {
  "zh-hans": {
    title: "隐私政策",
    paragraphs: [
      "本页内容待补充。正式隐私政策发布前，请以应用实际行为为准。",
      "本应用基于开源项目 hk-independent-bus-eta 二次开发，遵循 GPL-3.0 协议；到站与路线数据来自公开数据来源。",
      "联系方式待公布。",
    ],
  },
  zh: {
    title: "隱私政策",
    paragraphs: [
      "本頁內容待補充。正式隱私政策發布前，請以應用實際行為為準。",
      "本應用基於開源項目 hk-independent-bus-eta 二次開發，遵循 GPL-3.0 協議；到站與路線數據來自公開數據來源。",
      "聯絡方式待公布。",
    ],
  },
  en: {
    title: "Privacy Policy",
    paragraphs: [
      "This page is a placeholder. Until the formal privacy policy is published, please refer to the app's actual behaviour.",
      "This app is a derivative work of the open-source project hk-independent-bus-eta, licensed under GPL-3.0. Arrival and route data come from public data sources.",
      "Contact details to be announced.",
    ],
  },
};

const PrivacyPolicy = () => <PlaceholderNotice copy={copy} />;

export default PrivacyPolicy;
