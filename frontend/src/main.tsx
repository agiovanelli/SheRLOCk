import { StrictMode } from "react"
import { createRoot } from "react-dom/client"

import { TooltipProvider } from "@/components/ui/tooltip"
import { ThemeProvider } from "@/app/providers/ThemeProvider"
import { useCompilerClientStore } from "@/stores/compilerClientStore"
import { connectAstPreviewCompilerClient } from "@/services/compiler/astPreviewCompilerClient"

import "./index.css"
import App from "./App.tsx"

// L'anteprima è attivabile solo in sviluppo, esplicitamente.
if (import.meta.env.DEV && import.meta.env.VITE_COMPILER_AST_PREVIEW === "true") {
    void connectAstPreviewCompilerClient().then((client) => {
        if (client && !useCompilerClientStore.getState().client) {
            useCompilerClientStore.getState().setClient(client)
        }
    })
}

createRoot(document.getElementById("root")!).render(
    <StrictMode>
        <ThemeProvider defaultTheme="dark">
            <TooltipProvider delayDuration={300}>
                <App />
            </TooltipProvider>
        </ThemeProvider>
    </StrictMode>,
)
