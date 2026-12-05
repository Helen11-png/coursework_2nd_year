import welcomeHtml from "./demo-templates/welcome.html?raw";
import promotionHtml from "./demo-templates/promotion.html?raw";
import digestHtml from "./demo-templates/digest.html?raw";

export const demoTemplates = [
  {
    name: "Приветственное письмо",
    htmlBody: welcomeHtml,
  },
  {
    name: "Рекламная акция",
    htmlBody: promotionHtml,
  },
  {
    name: "Информационная рассылка",
    htmlBody: digestHtml,
  },
];
