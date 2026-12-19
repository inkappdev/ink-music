# Save FLACs to a folder or Navidrome

In the Android full or desktop preview, open **Settings → Your music → FLAC downloads**. Choose **Choose folder** under **Save to**. The same folder receives individual downloads and downloads triggered by **When I like a song**. Choose **Reset to Music** to return to the default. Changing this setting affects future saves and leaves existing files where they are.

To try it without a server, open **Sources** or **More sources** and install a provider and pick **Download FLAC** from a matching song’s menu. A provider receives song details when Ink asks it for a match. Enable automatic downloads after a manual save works. Removing a heart keeps the file.

## Likes from other devices

Sign in to YouTube Music in Ink. Under **FLAC downloads**, open **Advanced** and enable **Likes from other devices**. Keep **When I like a song** enabled if you also want songs you heart in Ink on this device.

The first successful sync establishes a starting point. If it returns an empty list and the next sync finds multiple songs, Ink uses those songs as the starting point to avoid downloading an older collection. You can still save them manually. Later syncs check the newest likes against the previous list. Ink skips older pages and likes already visible on this device. If the account changes or the lists no longer overlap, Ink starts fresh. Turn the option off to clear the saved checkpoint. It contains the account handle or name and up to 100 song IDs.

Ink runs this check during its normal YouTube Music sync. Open Ink and refresh the account to check now. Choose one device to handle remote likes if several devices save to the same library. Avoid running a separate download watcher against the same library. Check the song menu to retry a failed download.

## Send downloads to Navidrome

Navidrome reads audio from a library folder. Ink needs separate permission to write to a folder that Navidrome scans. You can keep the Navidrome container’s music mount read-only.

1. Find the library folder on your server. For example, if Docker maps `/srv/music:/music:ro`, create `/srv/music/Incoming` on the host. On Umbrel, open the drive containing the library in Files and create **Incoming** inside its music folder.
2. If Ink runs on that computer, choose **Incoming** directly. Otherwise use the server’s file sharing settings to share just **Incoming** over SMB. Give a dedicated user permission to read, create, rename and delete files there. Make sure Navidrome can read new files. Keep SMB on your private network or VPN.
3. Connect from the device running Ink using one of the methods below. Select that folder in **Save to**.
4. Download one song. Check that **Artist - Title.flac** appears on the server. Wait for Navidrome’s scan or run a quick scan from its administration menu. Refresh your server library in Ink.

### Desktop

On Windows, map the share to a drive. On macOS, use Finder’s **Go → Connect to Server** and enter `smb://server/Incoming`. On Linux use a mounted filesystem path visible to the folder picker. For a temporary mount with `cifs-utils` installed, replace the example host, share and username below. The mount command prompts for the share password.

```sh
mkdir -p "$HOME/Navidrome-Incoming"
sudo mount -t cifs //server/Incoming "$HOME/Navidrome-Incoming" -o "username=inkwriter,uid=$(id -u),gid=$(id -g),vers=3.0"
```

Choose the mounted folder only after you can see the share. Reconnect before downloading after a restart. Ink checks the selected filesystem before writing and skips files with the same name.

### Android

Add the share in an SMB app that provides writable folders to Android’s system file picker. Open **Choose folder**, open the side menu, select the share and tap **Use this folder**. Some file managers only show shares inside their own app. If the share is missing or read-only, choose a local folder and configure a one-way folder sync to the server instead. A sync tool can send files later when you return home. Disable deletion propagation if you want server copies to survive phone cleanup.

### Troubleshooting

- **Check folder access** means the share may be offline, the permission may have expired, or the folder may be full. Reconnect, choose the folder again and retry the download. Ink does not queue failed network writes for later.
- **Already in** means the destination already has that filename. Ink leaves it alone.
- **No FLAC available** means no source returned a matching usable file. Changing the destination cannot add catalog access.
- **Cloud folder** is a download source for direct HTTPS files. Use **Save to** for the output.

See [Navidrome’s configuration guide](https://www.navidrome.org/docs/usage/configuration/options/) for library and scanner settings.

## Optional Mornye Python server

A Mornye server can supply files from another library while Navidrome remains your playback server. Skip this section if you only want to save files to Navidrome.

1. Follow the [Mornye Docker guide](https://github.com/mornyeapp/Mornye-Python/blob/main/docs/guide/docker.md) to start the web service with persistent storage. Use a separate library for testing.
2. Set `MORNYE_SUBSONIC_PASSWORD` to a unique password in the container’s private environment and restart the service. The default Subsonic username is `mornye`. See [Subsonic setup](https://github.com/mornyeapp/Mornye-Python/blob/main/docs/guide/subsonic.md).
3. Confirm that Mornye can find a FLAC you own. Its [extensions guide](https://github.com/mornyeapp/Mornye-Python/blob/main/docs/guide/extensions.md) explains how to review optional providers. Hosting the service alone supplies no commercial catalog.
4. In Ink’s **FLAC downloads → Advanced → Mornye Python → Set up**, enter the service’s HTTPS base address without `/rest`, username and Subsonic password. For a server on the same computer, HTTP on loopback also works. Ink saves a reusable authentication token locally. Disconnect to remove it.
5. Try **Download FLAC** with a song in that library. The output goes to the **Save to** folder you chose in Ink.
