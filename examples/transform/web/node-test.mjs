// Headless Node runner for the wasm demo. Requires `copyWebAssets` first.
import { initLibJpegKmp } from '@enaium/libjpeg-turbo-kmp';

await initLibJpegKmp();
await import('./libjpeg-turbo-kmp-examples-transform.mjs');
