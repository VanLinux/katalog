#!/usr/bin/env bash
# Run in a Fedora container with repo mounted at its project root.
set -euo pipefail
[[ $# == 2 ]] || exit 2
version=$1; archive=$(realpath "$2")
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && -s "$archive" ]]
dnf -y install rpm-build tar gzip findutils coreutils
top=$(mktemp -d)
trap 'rm -rf "$top"' EXIT
mkdir -p "$top"/{BUILD,BUILDROOT,RPMS,SOURCES,SPECS,SRPMS}
cp "$archive" "$top/SOURCES/Katalog-$version-Linux-x64.tar.gz"
rpmbuild -bb --define "_topdir $top" --define "katalog_version $version" packaging/linux/katalog.spec
mapfile -t packages < <(find "$top/RPMS" -name 'katalog-vanlinux-*.rpm')
[[ "${#packages[@]}" == 1 ]]
out="Katalog-$version-Linux-x86_64.rpm"
cp "${packages[0]}" "$out"
rpm -qp --qf '%{NAME} %{VERSION} %{ARCH}\n' "$out"
[[ "$(rpm -qp --qf '%{NAME} %{VERSION} %{ARCH}' "$out")" == "katalog-vanlinux $version x86_64" ]]
# Exercise an actual dnf upgrade over a previous-version fixture, not a removal.
cat > "$top/SPECS/fixture.spec" <<'SPEC'
Name: katalog-vanlinux
Version: 0.0.1
Release: 1
Summary: Katalog upgrade test fixture
License: GPL-3.0-only
BuildArch: x86_64
%description
Test fixture, never distributed.
%install
install -d %{buildroot}/opt/katalog-vanlinux
echo fixture > %{buildroot}/opt/katalog-vanlinux/old-fixture
%files
/opt/katalog-vanlinux
SPEC
rpmbuild -bb --define "_topdir $top" "$top/SPECS/fixture.spec"
fixture=$(find "$top/RPMS" -name 'katalog-vanlinux-0.0.1-*.rpm' -print -quit)
[[ -s "$fixture" ]]
export XDG_DATA_HOME="$top/user-data"
mkdir -p "$XDG_DATA_HOME/katalog-desktop"
printf 'catalogue sentinel' > "$XDG_DATA_HOME/katalog-desktop/catalog.json"
dnf -y install "$fixture"
dnf -y upgrade "$PWD/$out"
[[ "$(rpm -q --qf '%{VERSION}' katalog-vanlinux)" == "$version" ]]
[[ "$(cat "$XDG_DATA_HOME/katalog-desktop/catalog.json")" == 'catalogue sentinel' ]]
[[ -x /opt/katalog-vanlinux/bin/Katalog && -x /usr/bin/katalog-vanlinux ]]
[[ "$(cat /opt/katalog-vanlinux/lib/app/katalog-install-format)" == rpm ]]
/opt/katalog-vanlinux/lib/runtime/bin/java -version
echo "Actualización RPM verificada en Fedora."
