import { describe, expect, it } from "vitest"
import {
    getDiagnosticCategory,
    getDiagnosticEmptyMessage,
    getQualityWarningCount,
    filterDiagnostics,
    sortDiagnostics,
} from "@/features/diagnostics/utils/diagnosticUtils"
import { ANALYSIS_PHASE_ORDER, type Diagnostic } from "@/types/diagnostic"
const warning: Diagnostic = {
    id: "warning",
    code: "W001",
    phase: "semantic",
    severity: "warning",
    message: "Unused variable",
}
const error: Diagnostic = { ...warning, id: "error", severity: "error" }
describe("diagnosticUtils", () => {
    it("distinguishes partial, complete and unreported analysis phases", () => {
        const phases = ANALYSIS_PHASE_ORDER.map((phase) => ({
            phase,
            status: "COMPLETED" as const,
        }))
        expect(getDiagnosticEmptyMessage(phases)).toMatchObject({
            title: "No problems detected",
            showSuccess: true,
        })
        expect(
            getDiagnosticEmptyMessage([
                ...phases.slice(0, 3),
                { phase: "semantic", status: "NOT_EXECUTED" },
            ]),
        ).toMatchObject({
            title: "No problems in completed phases",
            showSuccess: true,
        })
        expect(getDiagnosticEmptyMessage()).toMatchObject({
            title: "No diagnostics reported",
            showSuccess: false,
        })
        expect(
            getDiagnosticEmptyMessage([phases[0], { phase: "syntactic", status: "FAILED" }]),
        ).toMatchObject({ title: "No diagnostics reported", showSuccess: false })
    })
    it("classifies quality warnings by code and severity independently of phase", () => {
        expect(getDiagnosticCategory(warning)).toBe("test-quality")
        expect(getDiagnosticCategory({ ...warning, phase: "data-flow" })).toBe("test-quality")
        expect(getDiagnosticCategory(error)).toBe("semantic")
        expect(getQualityWarningCount([warning, error, { ...warning, code: "W999" }])).toBe(1)
    })
    it("combines search, severity and category filters", () => {
        expect(filterDiagnostics([warning, error], "warning", " UNUSED ", "test-quality")).toEqual([
            warning,
        ])
        expect(filterDiagnostics([warning, error], "error", "unused", "test-quality")).toEqual([])
    })
    it("sorts errors before warnings without mutating the input", () => {
        const items = [warning, error]
        expect(sortDiagnostics(items)).toEqual([error, warning])
        expect(items).toEqual([warning, error])
    })
})
