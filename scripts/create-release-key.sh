#!/bin/bash
# Create the release signing key once and the signing.env that build.sh reads.
set -euo pipefail
DIR="${XDG_CONFIG_HOME:-$HOME/.config}/fridge-door-tv"
KEYSTORE="$DIR/release.keystore"
ENV_FILE="$DIR/signing.env"

if [[ -e $KEYSTORE ]]; then
    echo "a key already exists: $KEYSTORE" >&2
    exit 1
fi

read -rs -p "New key password (at least 6 characters): " KEY_PASSWORD; echo
read -rs -p "Repeat the password: " REPEATED; echo
if [[ $KEY_PASSWORD != "$REPEATED" ]]; then
    echo "the passwords differ" >&2
    exit 1
fi
export KEY_PASSWORD

mkdir -p "$DIR"
chmod 700 "$DIR"
keytool -genkeypair -keystore "$KEYSTORE" -storepass:env KEY_PASSWORD -keypass:env KEY_PASSWORD \
    -alias release -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Fridge Door" >/dev/null
umask 077
printf 'SIGNING_KEYSTORE=%q\nSIGNING_PASSWORD=%q\n' "$KEYSTORE" "$KEY_PASSWORD" > "$ENV_FILE"

echo "created $KEYSTORE"
echo "created $ENV_FILE"
echo "back up both files outside this computer; without them no update can be installed"
