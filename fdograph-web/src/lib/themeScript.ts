export const THEME_KEY = "fdograph.theme";

/** Runs before the first paint (see layout.tsx), so a dark page does not flash white. */
export const THEME_SCRIPT = `try{var t=localStorage.getItem("${THEME_KEY}");if(!t&&window.matchMedia("(prefers-color-scheme: dark)").matches)t="dark";if(t==="dark")document.documentElement.classList.add("dark")}catch(e){}`;
