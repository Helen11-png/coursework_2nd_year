import { useState } from "react";

function TemplatePreview({ html, name }) {
  // Текущий режим: компьютер или телефон
  const [device, setDevice] = useState("desktop");

  return (
    <div className="template-preview">
      <div
        className="template-preview-toolbar"
        role="group"
        aria-label="Режим предпросмотра"
      >
        <button
          type="button"
          className={`template-preview-mode ${
            device === "desktop" ? "is-active" : ""
          }`}
          onClick={() => setDevice("desktop")}
          aria-pressed={device === "desktop"}
        >
          Компьютер
        </button>

        <button
          type="button"
          className={`template-preview-mode ${
            device === "mobile" ? "is-active" : ""
          }`}
          onClick={() => setDevice("mobile")}
          aria-pressed={device === "mobile"}
        >
          Телефон
        </button>
      </div>

      <div className="template-preview-stage">
        <iframe
          title={`Предпросмотр письма «${name}»`}
          srcDoc={html || "<p>Письмо пока пустое.</p>"}
          sandbox="allow-popups allow-popups-to-escape-sandbox"
          referrerPolicy="no-referrer"
          className={`template-preview-frame ${
            device === "mobile" ? "is-mobile" : ""
          }`}
        />
      </div>
    </div>
  );
}

export default TemplatePreview;
