%global debug_package %{nil}
%global __os_install_post %{nil}
Name:           katalog-vanlinux
Version:        %{katalog_version}
Release:        1%{?dist}
Summary:        Katalog personal collection manager
License:        GPL-3.0-only
URL:            https://github.com/VanLinux/katalog
Source0:        Katalog-%{version}-Linux-x64.tar.gz
BuildArch:      x86_64
# The runtime is bundled. These are host libraries required by Swing/JDK on Fedora.
AutoReqProv:    no
Requires:       glibc >= 2.35
Requires:       libgcc, libstdc++, libX11, libXext, libXi, libXrender, libXtst
Requires:       libXcursor, libXrandr, libXinerama, libxcb
Requires:       freetype, fontconfig, zlib, alsa-lib, gtk3

%description
Manage your collection of books, comics, records and other objects.
Includes the Java runtime and keeps your catalogue in your user data directory.

%prep
%setup -q -n Katalog

%build

%install
install -d "%{buildroot}/opt/katalog-vanlinux"
cp -a . "%{buildroot}/opt/katalog-vanlinux/"
printf 'rpm\n' > "%{buildroot}/opt/katalog-vanlinux/lib/app/katalog-install-format"
install -d "%{buildroot}%{_bindir}" "%{buildroot}%{_datadir}/applications"
cat > "%{buildroot}%{_bindir}/katalog-vanlinux" <<'SH'
#!/bin/sh
exec /opt/katalog-vanlinux/bin/Katalog "$@"
SH
chmod 755 "%{buildroot}%{_bindir}/katalog-vanlinux"
cat > "%{buildroot}%{_datadir}/applications/katalog-vanlinux.desktop" <<'DESKTOP'
[Desktop Entry]
Type=Application
Name=Katalog
Comment=Catálogo personal
Exec=/opt/katalog-vanlinux/bin/Katalog
Icon=accessories-text-editor
Terminal=false
Categories=Utility;
StartupNotify=true
DESKTOP

%files
/opt/katalog-vanlinux
%{_bindir}/katalog-vanlinux
%{_datadir}/applications/katalog-vanlinux.desktop
