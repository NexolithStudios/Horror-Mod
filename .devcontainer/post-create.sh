
#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(pwd)"

# Oh My Posh
mkdir -p "$HOME/.local/bin"

curl -fsSL https://ohmyposh.dev/install.sh |
  bash -s -- -d "$HOME/.local/bin"

mkdir -p "$HOME/.config/oh-my-posh"

cp "$PROJECT_ROOT/.devcontainer/theme.omp.json" \
  "$HOME/.config/oh-my-posh/theme.omp.json"

# Oh My Zsh plugins
ZSH_CUSTOM="${ZSH_CUSTOM:-$HOME/.oh-my-zsh/custom}"

if [ ! -d "$ZSH_CUSTOM/plugins/zsh-autosuggestions" ]; then
  git clone --depth=1 \
    https://github.com/zsh-users/zsh-autosuggestions \
    "$ZSH_CUSTOM/plugins/zsh-autosuggestions"
fi

if [ ! -d "$ZSH_CUSTOM/plugins/zsh-syntax-highlighting" ]; then
  git clone --depth=1 \
    https://github.com/zsh-users/zsh-syntax-highlighting \
    "$ZSH_CUSTOM/plugins/zsh-syntax-highlighting"
fi

# Configure Oh My Zsh
sed -i 's/^ZSH_THEME=.*/ZSH_THEME=""/' "$HOME/.zshrc"

sed -i \
  's/^plugins=(.*)/plugins=(git zsh-autosuggestions zsh-syntax-highlighting)/' \
  "$HOME/.zshrc"

# Initialize Oh My Posh
if ! grep -q 'oh-my-posh init' "$HOME/.zshrc"; then
  cat >> "$HOME/.zshrc" <<'EOF'

export PATH="$HOME/.local/bin:$PATH"

eval "$(oh-my-posh init zsh --config ~/.config/oh-my-posh/theme.omp.json)"
EOF
fi

# Global Prettier + Java plugin
PRETTIER_HOME="$HOME/.config/prettier-java"

DENO_BIN="$(command -v deno || true)"

if [ -z "$DENO_BIN" ]; then
  DENO_BIN="$HOME/.deno/bin/deno"
fi

if [ ! -x "$DENO_BIN" ]; then
  echo "Error: Deno is not installed or executable."
  exit 1
fi

mkdir -p "$PRETTIER_HOME"

# Global dependency configuration
cat > "$PRETTIER_HOME/deno.json" <<'EOF'
{
  "nodeModulesDir": "auto",
  "dependencies": {
    "prettier": "npm:prettier@3.10.3",
    "prettier-plugin-java": "npm:prettier-plugin-java@2.12.0"
  }
}
EOF

# Install global dependencies
(
  cd "$PRETTIER_HOME"
  "$DENO_BIN" install
)

# Verify Java plugin installation
PRETTIER_JAVA_PLUGIN="$PRETTIER_HOME/node_modules/prettier-plugin-java/dist/index.mjs"

if [ ! -f "$PRETTIER_JAVA_PLUGIN" ]; then
  echo "Error: prettier-plugin-java was not installed correctly."
  exit 1
fi

# Configure global Prettier command
cat > "$PRETTIER_HOME/prettier.zsh" <<EOF
# Global Prettier with Java support
PRETTIER_HOME="$PRETTIER_HOME"
PRETTIER_JAVA_PLUGIN="$PRETTIER_JAVA_PLUGIN"
DENO_BIN="$DENO_BIN"

prettier() {
  if [[ ! -f "\$PRETTIER_JAVA_PLUGIN" ]]; then
    print -u2 "Error: Java Prettier plugin not found."
    return 1
  fi

  "\$DENO_BIN" run -A \
    --config "\$PRETTIER_HOME/deno.json" \
    npm:prettier \
    --plugin "\$PRETTIER_JAVA_PLUGIN" \
    "\$@"
}
EOF

# Load global Prettier configuration in Zsh
if ! grep -Fq 'prettier-java/prettier.zsh' "$HOME/.zshrc"; then
  cat >> "$HOME/.zshrc" <<'EOF'

# Global Prettier
source "$HOME/.config/prettier-java/prettier.zsh"
EOF
fi

echo "Java development environment configured!"
echo "Prettier: 3.10.3"
echo "Java plugin: 2.12.0"
