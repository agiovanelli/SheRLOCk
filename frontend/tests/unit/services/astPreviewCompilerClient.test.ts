import { describe, expect, it, vi } from "vitest"

import {
    connectAstPreviewCompilerClient,
    createAstPreviewCompilerClient,
} from "@/services/compiler/astPreviewCompilerClient"
import { createAstPreviewFixture, createContextFixture } from "../../fixtures/compilerFixture"

const apiUrl = "http://127.0.0.1:8080/api/compiler"

describe("AST preview compiler client", () => {
    it("sends analysis metadata and binary library parts with the abort signal", async () => {
        const response = createAstPreviewFixture()
        const fetcher = vi.fn<typeof fetch>().mockResolvedValue(Response.json(response))
        const client = createAstPreviewCompilerClient(fetcher)
        const signal = new AbortController().signal
        const context = {
            ...createContextFixture(),
            libraries: [
                { libraryId: "lib", libraryName: "math.jar", file: new File(["jar"], "math.jar") },
            ],
        }
        const result = await client.analyze({ requestId: "request-1", context }, { signal })
        expect(result).toEqual(response)

        const [url, options] = fetcher.mock.calls[0]
        expect(url).toBe(apiUrl + "/analyze/ast")
        expect(options?.signal).toBe(signal)
        expect(options?.headers).toEqual({ Accept: "application/json" })
        const form = options?.body as FormData
        const metadata = form.get("request") as Blob
        expect(metadata.type).toBe("application/json")
        expect(JSON.parse(await metadata.text())).toEqual({
            requestId: "request-1",
            context: {
                source: context.source,
                libraryRevision: context.libraryRevision,
                libraries: [{ libraryId: "lib", libraryName: "math.jar" }],
            },
        })
        expect(await (form.get("library.lib") as File).text()).toBe("jar")
    })

    it("sends library discovery to its own endpoint", async () => {
        const fetcher = vi.fn<typeof fetch>().mockResolvedValue(
            Response.json({ requestId: "r", libraryRevision: 0, libraries: [], functions: [] }),
        )
        const client = createAstPreviewCompilerClient(fetcher)
        await client.discoverLibraries({ requestId: "r", libraryRevision: 0, libraries: [] })
        expect(fetcher.mock.calls[0][0]).toBe(apiUrl + "/discover-libraries")
    })

    it("rejects HTTP errors and unexpected full-analysis status", async () => {
        const fetcher = vi
            .fn<typeof fetch>()
            .mockResolvedValueOnce(new Response(null, { status: 501 }))
            .mockResolvedValueOnce(
                Response.json({ ...createAstPreviewFixture(), status: "SUCCESS" }),
            )
        const client = createAstPreviewCompilerClient(fetcher)
        const request = { requestId: "request-1", context: createContextFixture() }
        await expect(client.analyze(request)).rejects.toThrow("HTTP 501")
        await expect(client.analyze(request)).rejects.toThrow("Unexpected analysis preview status")
    })

    it("only connects to a compatible backend", async () => {
        const fetcher = vi
            .fn<typeof fetch>()
            .mockResolvedValueOnce(
                Response.json({
                    status: "UP",
                    apiVersion: "1",
                    capabilities: { discoverLibraries: true, analyze: false },
                }),
            )
            .mockResolvedValueOnce(Response.json({ status: "UP", apiVersion: "2" }))
            .mockRejectedValueOnce(new Error("offline"))

        expect(await connectAstPreviewCompilerClient(fetcher)).not.toBeNull()
        expect(await connectAstPreviewCompilerClient(fetcher)).toBeNull()
        expect(await connectAstPreviewCompilerClient(fetcher)).toBeNull()
    })
})
