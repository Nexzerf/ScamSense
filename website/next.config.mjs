/** Static export: the whole site is plain HTML/CSS/JS in `out/`, so any static host works. */
const nextConfig = {
  output: "export",
  images: { unoptimized: true },
  trailingSlash: true,
  poweredByHeader: false,
};
export default nextConfig;
