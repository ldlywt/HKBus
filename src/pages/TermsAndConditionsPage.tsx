import PlaceholderNotice, {
  type PlaceholderCopy,
} from "../components/PlaceholderNotice";

const copy: PlaceholderCopy = {
  "zh-hans": {
    title: "使用条款",
    paragraphs: [
      "本页内容待补充。正式使用条款发布前，请以应用实际行为为准。",
      "本应用基于开源项目 hk-independent-bus-eta 二次开发，遵循 GPL-3.0 协议；到站与路线数据来自公开数据来源，到站时间仅供参考，请以运营商公布为准。",
      "联系方式待公布。",
    ],
  },
  zh: {
    title: "使用條款",
    paragraphs: [
      "本頁內容待補充。正式使用條款發布前，請以應用實際行為為準。",
      "本應用基於開源項目 hk-independent-bus-eta 二次開發，遵循 GPL-3.0 協議；到站與路線數據來自公開數據來源，到站時間僅供參考，請以營運商公布為準。",
      "聯絡方式待公布。",
    ],
  },
  en: {
    title: "Terms and Conditions",
    paragraphs: [
      "This page is a placeholder. Until the formal terms are published, please refer to the app's actual behaviour.",
      "This app is a derivative work of the open-source project hk-independent-bus-eta, licensed under GPL-3.0. Arrival and route data come from public data sources; arrival times are for reference only, please rely on the operators' official information.",
      "Contact details to be announced.",
    ],
  },
};

const TermsAndConditions = () => <PlaceholderNotice copy={copy} />;

export default TermsAndConditions;
