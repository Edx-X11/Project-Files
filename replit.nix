{ pkgs }: {
  deps = [
    pkgs.jdk21_headless
    pkgs.maven
    pkgs.jdt-language-server
  ];
}
