package com.sadique.launcher.mobile;

import android.content.SharedPreferences;
import java.util.*;

/** Home app folders. A folder sits on Home as one "folder:<id>" token; its apps stay component keys in their own list. */
final class Folders {
    private Folders() { }

    private static String field(String id,String name) { return "folder."+id+"."+name; }

    /** Folder ids in Home order, taken from the Home token list. */
    static List<String> ids(SharedPreferences prefs) {
        List<String> out=new ArrayList<>();
        for(String token:HomeOrder.decode(prefs.getString("home",""))) if(HomeOrder.isFolder(token)) out.add(HomeOrder.folderId(token));
        return out;
    }
    static String name(SharedPreferences prefs,String id) {
        String stored=prefs.getString(field(id,"name"),"");
        return stored==null||stored.trim().isEmpty()?"Folder":stored;
    }
    static List<String> keys(SharedPreferences prefs,String id) { return HomeOrder.decode(prefs.getString(field(id,"apps"),"")); }
    static String folderContaining(SharedPreferences prefs,String key) {
        for(String id:ids(prefs)) if(keys(prefs,id).contains(key)) return id;
        return null;
    }

    /** Puts one Home app into a new folder, replacing the app tile in place. */
    static String create(SharedPreferences prefs,String key) {
        String id=Long.toString(System.currentTimeMillis(),36);
        List<String> home=HomeOrder.decode(prefs.getString("home",""));
        int at=home.indexOf(key); String token=HomeOrder.folderToken(id);
        if(at>=0) home.set(at,token); else home.add(token);
        prefs.edit().putString(field(id,"name"),"Folder").putString(field(id,"apps"),HomeOrder.encode(Collections.singletonList(key))).putString("home",HomeOrder.encode(home)).apply();
        return id;
    }
    /** Moves a Home app into an existing folder. */
    static void addApp(SharedPreferences prefs,String folderId,String key) {
        List<String> apps=keys(prefs,folderId); if(!apps.contains(key)) apps.add(key);
        List<String> home=HomeOrder.decode(prefs.getString("home","")); home.remove(key);
        prefs.edit().putString(field(folderId,"apps"),HomeOrder.encode(apps)).putString("home",HomeOrder.encode(home)).apply();
    }
    static void move(SharedPreferences prefs,String folderId,String key,int delta) {
        prefs.edit().putString(field(folderId,"apps"),HomeOrder.encode(HomeOrder.move(keys(prefs,folderId),key,delta))).apply();
    }
    /** Takes one app back to Home right after its folder; a folder left empty is removed from Home. */
    static void removeApp(SharedPreferences prefs,String folderId,String key) {
        List<String> apps=keys(prefs,folderId); apps.remove(key);
        String token=HomeOrder.folderToken(folderId);
        List<String> home=HomeOrder.decode(prefs.getString("home","")); int at=home.indexOf(token);
        android.content.SharedPreferences.Editor edit=prefs.edit();
        if(apps.isEmpty()) {
            if(at>=0) home.set(at,key); else home.add(key);
            edit.remove(field(folderId,"name")).remove(field(folderId,"apps"));
        } else {
            if(at>=0) home.add(at+1,key); else home.add(key);
            edit.putString(field(folderId,"apps"),HomeOrder.encode(apps));
        }
        edit.putString("home",HomeOrder.encode(home)).apply();
    }
    /** Removes the folder and puts its apps back where the folder tile was. */
    static void dissolve(SharedPreferences prefs,String folderId) {
        String token=HomeOrder.folderToken(folderId);
        List<String> home=HomeOrder.decode(prefs.getString("home","")); int at=home.indexOf(token);
        List<String> apps=keys(prefs,folderId);
        if(at>=0) home.remove(at);
        if(at>=0) home.addAll(at,apps); else home.addAll(apps);
        prefs.edit().remove(field(folderId,"name")).remove(field(folderId,"apps")).putString("home",HomeOrder.encode(home)).apply();
    }
    static void rename(SharedPreferences prefs,String folderId,String name) {
        String clean=name==null?"":name.trim(); if(clean.isEmpty()) return;
        prefs.edit().putString(field(folderId,"name"),clean).apply();
    }
}
