import { cp, mkdir } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const webDirectory = resolve(projectRoot, "www");
const webFiles = ["index.html", "manifest.json", "custom.css", "css", "js", "assets"];

await mkdir(webDirectory, { recursive: true });

for (const file of webFiles) {
    await cp(resolve(projectRoot, file), resolve(webDirectory, file), {
        force: true,
        recursive: true,
    });
}

console.log("Copied Radio 1nicaFM web assets to www/.");
