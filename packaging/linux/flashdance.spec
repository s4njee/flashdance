# Used by packages.sh, which says where the unpacked tarball is.
%global debug_package %{nil}
%global _build_id_links none
# Its programs and jars stay as they are: Java was started once with these very files.
%global __os_install_post %{nil}

Name: flashdance
Version: %{flashdance_version}
Release: 1
Summary: Study flashcards with spaced repetition
# Flashdance's own. Java, JLayer and the others inside keep theirs: see the copyright file.
License: MIT
URL: https://github.com/s4njee/flashdance
# It brings its own Java, whose libraries are nobody else's business. By file name, as distributions name packages differently.
AutoReqProv: no
Requires: libasound.so.2()(64bit)
Requires: libfontconfig.so.1()(64bit)
Requires: libfreetype.so.6()(64bit)
Requires: libGL.so.1()(64bit)
Requires: libstdc++.so.6()(64bit)
Requires: libX11.so.6()(64bit)
Requires: libXext.so.6()(64bit)
Requires: libXi.so.6()(64bit)
Requires: libXrender.so.1()(64bit)
Requires: libXtst.so.6()(64bit)
Requires: libz.so.1()(64bit)
Requires: hicolor-icon-theme

%description
Flashdance shows each card when you are about to forget it. It imports Anki decks with their pictures, sounds
and schedule, and syncs through a WebDAV folder of your own.

%install
DESTDIR=%{buildroot} %{source_root}/install.sh /usr
install -Dm644 %{copyright_file} %{buildroot}/usr/share/doc/flashdance/copyright
chmod -R u=rwX,go=rX %{buildroot}

%files
%defattr(-,root,root)
/usr/bin/flashdance
/usr/lib/flashdance-app
/usr/share/applications/dev.flashdance.app.desktop
/usr/share/mime/packages/dev.flashdance.app.xml
/usr/share/metainfo/dev.flashdance.app.metainfo.xml
/usr/share/icons/hicolor/*/apps/dev.flashdance.app.*
/usr/share/doc/flashdance
