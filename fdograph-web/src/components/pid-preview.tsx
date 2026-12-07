"use client";

import dynamic from "next/dynamic";
import { useTheme } from "@/lib/theme";

const PidComponent = dynamic(
    () => import("@kit-data-manager/react-pid-component").then((m) => m.PidComponent),
    { ssr: false, loading: () => <span className="text-sm text-muted">Loading preview…</span> },
);

interface PidPreviewProps {
    value: string;
    /** Restrict detection to this pid-component renderer first (see `renderers` prop of pid-component). */
    renderer?: string;
    levelOfSubcomponents?: number;
    openByDefault?: boolean;
    emphasize?: boolean;
}

/** Thin wrapper around the pid-component web component that follows the app theme. */
export function PidPreview({
                               value,
                               renderer,
                               levelOfSubcomponents = 1,
                               openByDefault = false,
                               emphasize = true,
                           }: PidPreviewProps) {
    const { theme } = useTheme();
    return (
        <PidComponent
            value={value}
            renderers={renderer ? JSON.stringify([renderer]) : undefined}
            darkMode={theme}
            levelOfSubcomponents={levelOfSubcomponents}
            openByDefault={openByDefault}
            emphasizeComponent={emphasize}
        />
    );
}
