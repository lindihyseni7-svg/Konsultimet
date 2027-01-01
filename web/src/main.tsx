import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { Demo } from "./demo";
import { Home } from "./home";
import { Frame, usePath } from "./parts";
import "./style.css";
import { useWords } from "./words";

function App() {
  const [, page, code] = usePath().split("/"), { t } = useWords();
  return <Frame>{page === "demo" && code ? <Demo key={code} code={code} /> : page ? <div className="wrap py-28"><h1 className="text-6xl">{t("Këtu nuk ka asgjë.", "There is nothing here.")}</h1></div> : <Home />}</Frame>;
}
createRoot(document.getElementById("root")!).render(<StrictMode><App /></StrictMode>);
