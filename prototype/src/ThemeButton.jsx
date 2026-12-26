import React from "react";
import { Moon, Sun } from "lucide-react";

export function ThemeButton({ dark, toggle }) {
  const label = dark ? "Light mode" : "Dark mode";
  return (
    <button title={label} aria-label={label} onClick={toggle}>
      {dark ? <Sun /> : <Moon />}
    </button>
  );
}
