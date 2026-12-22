package com.nodieu.videonotebook;

import android.app.Activity;
import android.content.Intent;

import java.util.List;

/** What the 2.0 screens (Studio, Board, Calendar, Search, Trash...) need from the main screen. */
interface App {

    interface Result { void onResult(Intent data); }

    Activity activity();

    List<VideoItem> videos();

    List<Folder> folders();

    Folder folder(String id);

    String folderName(String id);

    /** Videos of a folder in their arranged order ("" = Unsorted). */
    List<VideoItem> inFolder(String folderId);

    /** Saves videos and folders and redraws the main screen. */
    void saveAll();

    /** Saves quickly without redrawing (while typing). */
    void persist();

    /** Publishes / unpublishes with the usual feedback (sound, confetti at 100%). */
    void setPublished(VideoItem v, boolean on);

    /** Opens the video's folder and its quick panel. */
    void openVideo(VideoItem v);

    void openFolder(String folderId);

    /** Forgets the cached poster so a new poster frame shows. */
    void clearPoster(VideoItem v);

    void startForResult(Intent i, Result r);

    void snack(String message);
}
