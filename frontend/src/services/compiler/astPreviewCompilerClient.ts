import type { CompilerClient, CompilerClientOptions } from "./compilerClient"

import type { AnalyzeResponse, CompilerLibrary, LibraryDiscoveryResponse } from "@/types/compiler"

const API_URL = "http://127.0.0.1:8080/api/compiler"

// Separa i metadati JSON dai file secondo il contratto multipart del backend.
function libraryReferences(libraries: readonly CompilerLibrary[]) {
    return libraries.map(({ libraryId, libraryName }) => ({ libraryId, libraryName }))
}

function multipart(metadata: object, libraries: readonly CompilerLibrary[]): FormData {
    const body = new FormData()
    body.append(
        "request",
        new Blob([JSON.stringify(metadata)], { type: "application/json" }),
        "request.json",
    )

    for (const library of libraries) {
        body.append("library." + library.libraryId, library.file, library.libraryName)
    }

    return body
}

// Client temporaneo: non rende disponibile la generazione o l'esecuzione.
export function createAstPreviewCompilerClient(fetcher: typeof fetch = fetch): CompilerClient {
    async function post<T>(
        endpoint: string,
        metadata: object,
        libraries: readonly CompilerLibrary[],
        options?: CompilerClientOptions,
    ): Promise<T> {
        const response = await fetcher(API_URL + endpoint, {
            method: "POST",
            headers: { Accept: "application/json" },
            body: multipart(metadata, libraries),
            signal: options?.signal,
        })

        if (!response.ok) {
            throw new Error(`Compiler request failed (HTTP ${response.status})`)
        }

        return (await response.json()) as T
    }

    return {
        discoverLibraries(request, options) {
            return post<LibraryDiscoveryResponse>(
                "/discover-libraries",
                {
                    requestId: request.requestId,
                    libraryRevision: request.libraryRevision,
                    libraries: libraryReferences(request.libraries),
                },
                request.libraries,
                options,
            )
        },

        async analyze(request, options) {
            const response = await post<AnalyzeResponse>(
                "/analyze/ast",
                {
                    requestId: request.requestId,
                    context: {
                        source: request.context.source,
                        libraryRevision: request.context.libraryRevision,
                        libraries: libraryReferences(request.context.libraries),
                    },
                },
                request.context.libraries,
                options,
            )

            if (response.status !== "PARTIAL" && response.status !== "INVALID_SOURCE") {
                throw new Error("Unexpected analysis preview status")
            }

            return response
        },

        async generate() {
            throw new Error("Test generation is not available in the AST preview")
        },

        async run() {
            throw new Error("Test execution is not available in the AST preview")
        },
    }
}

// Attiva il client soltanto se il backend locale risponde con la versione prevista.
export async function connectAstPreviewCompilerClient(
    fetcher: typeof fetch = fetch,
): Promise<CompilerClient | null> {
    try {
        const response = await fetcher(API_URL + "/status", {
            headers: { Accept: "application/json" },
            signal: AbortSignal.timeout(3000),
        })

        if (!response.ok) return null

        const status = (await response.json()) as {
            status?: string
            apiVersion?: string
            capabilities?: { discoverLibraries?: boolean }
        } | null

        if (
            status?.status !== "UP" ||
            status.apiVersion !== "1" ||
            status.capabilities?.discoverLibraries !== true
        ) {
            return null
        }

        return createAstPreviewCompilerClient(fetcher)
    } catch {
        return null
    }
}
