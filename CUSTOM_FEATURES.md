# BitChord Custom — Daftar Fitur Diego

Fork pribadi dari kushagrasinghx/BitChord (v1.10.1), untuk pemakaian pribadi.

## Fitur 1 — Favorite Music (diminta 2026-12-04)

Keinginan Diego: mengumpulkan musik favorit dalam 1 folder/koleksi, dan bisa
memutar musik yang hanya ada di folder tersebut (antrean putar dibatasi isi
folder favorit itu).

### Hasil pemetaan kode (2026-12-04)

- Yang sudah ada: `OfflinePlaylists` (app/.../data/OfflinePlaylists.kt)
  menyediakan playlist lokal "Liked songs" (`LIKED_ID = "liked"`, selalu
  pertama) — TAPI hanya untuk file di perangkat (`Song.localUri != null`),
  tidak untuk lagu streaming.
- Lagu streaming: like masuk ke status akun YouTube Music (`LikeState.kt`,
  `LikeStatus`, playlist "Liked Music" / LM di Library), terikat akun —
  bukan koleksi favorit lokal milik pengguna sendiri.
- Jadi celah fiturnya: koleksi favorit lokal yang menampung lagu streaming
  (dan idealnya juga file lokal), disimpan di perangkat, dengan halaman
  folder sendiri dan tombol Play yang memutar hanya isi folder itu.

### Keputusan cakupan (Diego, 2026-12-04)

GABUNGAN: satu folder favorit menampung lagu streaming DAN file lokal.

### Jalur build (diputuskan 2026-12-04)

- Mesin ini tidak punya JDK/Android SDK, jadi APK dibangun oleh GitHub
  Actions di fork Diego: workflow `check.yml` menjalankan
  `assembleDevDebug` dan mengunggah artefak `bitchord-dev-debug`.
- Flavor dev memakai applicationId `com.dev.bitchord`, jadi APK custom
  terpasang berdampingan dengan BitChord resmi tanpa menghapusnya.
- Workflow `android.yml` (release bertanda tangan resmi) tidak dipakai:
  fork tidak punya keystore resmi.

### Rancangan awal

- Store baru meniru pola `OfflinePlaylists`: satu koleksi `FAVORITES_ID`
  yang disimpan sebagai JSON di SharedPreferences, lagu disimpan utuh
  (videoId + metadata + localUri bila ada).
- Aksi "Tambah ke Favorit" di menu lagu (SongActionsMenu) + ikon hati di
  Now Playing untuk lagu streaming maupun lokal.
- Halaman folder "Favorite Music" di Library / Local Music dengan
  Play All / Shuffle yang membangun antrean HANYA dari isi folder itu.
- Scope yang harus diputuskan: streaming saja, file lokal saja, atau gabungan.

### Status: SUDAH DIIMPLEMENTASIKAN (2026-12-04, belum di-build/di-push)

Cakupan gabungan sesuai keputusan Diego. Cara tiap kebutuhan dipenuhi:

- **Store baru** `app/.../data/Favorites.kt` — objek `Favorites`, meniru
  `OfflinePlaylists`: StateFlow + JSON di SharedPreferences sendiri
  (`bitchord_favorites`). Identitas lagu = `localUri ?: videoId`, jadi lagu
  streaming dan file lokal sama-sama bisa masuk. API: `init(context)`,
  `isFavorite`, `toggle`, `add`, `remove`, `clear`, `songs`,
  `favoriteKeys` (untuk menggambar hati), urutan terbaru-dulu.
  Di-init dari `AppSettings.init`, di samping `OfflinePlaylists.init`.
- **Aksi di menu lagu** — `SongActionsMenu` dapat parameter
  `isFavorite`/`onToggleFavorite` (default null, jadi pemanggil lain tidak
  berubah) dan baris "Add to favorites" / "Remove from favorites" berikon
  hati, tampil untuk streaming maupun lokal, masuk/keluar akun. Satu-satunya
  pemanggil (MainActivity) mengisinya dengan `Favorites.toggle(song)` dan
  status dari `Favorites.favoriteKeys`.
- **Halaman folder** — browseId khusus `local:favorites:all`
  (`Favorites.BROWSE_ID`):
  - `MainViewModel.browseTypeOf` mengenalinya sebagai PLAYLIST.
  - `MainViewModel.localPageState` mengisinya dari store; file lokal
    disaring lewat `LocalMediaRepository.present` (file yang sudah dihapus
    hilang dari halaman), lagu streaming dipertahankan apa adanya.
  - Pintu masuk: baris "Favorite Music" berikon hati di daftar folder
    Library (`LibraryPhoneParts.libraryLinks`, dengan jumlah lagu live),
    dan grup Favorite Music di tab Playlists Local Music tepat sesudah
    Liked (`Favorites.toGroup`, di `MainActivity.allPlaylistGroups`).
  - Play All / Shuffle memakai jalur DetailScreen + `playDetailSongs`
    yang sama dengan halaman playlist lain, jadi antrean dibangun HANYA
    dari isi folder favorit.
  - Baris lagu di halaman favorit dapat "Remove from this playlist"
    (cabang baru di rantai `onRemoveFromPlaylist` MainActivity, tanpa
    syarat localUri), dan halaman menyegarkan diri lewat LaunchedEffect
    pada `Favorites.songs`, meniru halaman playlist offline.
  - Ikon placeholder hati di `DetailScreen` dan `LocalFolder` untuk
    halaman/grup ini, dan prefix-nya dikecualikan dari `isDeviceFolder`
    supaya halamannya dirender sebagai halaman playlist biasa.
- **String** di `app/src/main/res/values/strings.xml`: `favorite_music`,
  `add_to_favorites`, `remove_from_favorites`, `favorites_empty`
  (subtitle memakai ulang `local_playlist_subtitle`).
- **Tes** `app/src/test/java/com/music/bitchord/FavoritesTest.kt` —
  meniru gaya `LocalPlaylistRemoveSongTest`: toggle streaming & file,
  identitas videoId vs localUri, urutan terbaru-dulu, dedupe, remove,
  dan pemangkasan field antrean pada baris tersimpan, semuanya lewat
  logika list murni store (persist disk dijaga saat prefs belum di-init,
  pola yang sama dengan `LocalPlaylistStore`).

Sengaja DITINGGALKAN:

- Tombol hati di Now Playing TIDAK diubah: hati di sana tetap berarti
  like akun YouTube / Liked lokal, sesuai aturan `likeStatusOf` yang ada.
  Favorit masuk lewat menu lagu (⋯), yang memang jalur minimum yang diminta.
- Round-trip JSON tidak dites di JVM: tes yang ada pun tidak melakukannya
  dan `org.json` di unit test lokal adalah stub Android.
- Modul tv/wearos/web tidak disentuh; perilaku `LikeState` akun tidak berubah.

## Fitur lain

- Belum ditentukan — Diego masih memikirkan (2026-12-04).
