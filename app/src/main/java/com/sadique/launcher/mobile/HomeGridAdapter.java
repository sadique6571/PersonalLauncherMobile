package com.sadique.launcher.mobile;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Home grid: apps and app folders in one ordered list, so a folder tile can sit between app tiles. */
final class HomeGridAdapter extends BaseAdapter {
    static final class Folder {
        final String id,name; final List<AppCatalog.Entry> apps;
        Folder(String id,String name,List<AppCatalog.Entry> apps) { this.id=id; this.name=name; this.apps=apps; }
    }
    private final Context context;
    private final MobileTheme theme;
    private final AppCatalog catalog;
    private List<Object> items=Collections.emptyList();
    HomeGridAdapter(Context context,MobileTheme theme,AppCatalog catalog) { this.context=context; this.theme=theme; this.catalog=catalog; }
    void set(List<Object> items) { this.items=items; notifyDataSetChanged(); }
    public int getCount() { return items.size(); }
    public Object getItem(int position) { return items.get(position); }
    public long getItemId(int position) { return position; }
    @Override public int getViewTypeCount() { return 2; }
    @Override public int getItemViewType(int position) { return getItem(position) instanceof Folder?1:0; }
    public View getView(int position,View recycled,ViewGroup parent) {
        Object item=getItem(position);
        if(item instanceof Folder) return folderView((Folder)item,recycled);
        LinearLayout tile=recycled instanceof LinearLayout?(LinearLayout)recycled:AppCatalog.Adapter.newTile(context,theme,true,true);
        AppCatalog.Adapter.bindTile(catalog,tile,(AppCatalog.Entry)item);
        return tile;
    }
    /** Folder tile: up to four app icons in a 2x2 preview on the theme's icon plate, with the folder name below. */
    private View folderView(Folder folder,View recycled) {
        LinearLayout tile=recycled instanceof LinearLayout?(LinearLayout)recycled:folderTile();
        LinearLayout preview=(LinearLayout)tile.getChildAt(0);
        for(int i=0;i<4;i++) {
            ImageView icon=(ImageView)((LinearLayout)preview.getChildAt(i/2)).getChildAt(i%2);
            icon.setTag(null);
            if(i<folder.apps.size()) { icon.setVisibility(View.VISIBLE); catalog.icon(folder.apps.get(i),icon); }
            else { icon.setVisibility(View.INVISIBLE); icon.setImageDrawable(null); }
        }
        ((TextView)tile.getChildAt(1)).setText(folder.name);
        tile.setContentDescription(folder.name+", folder, "+folder.apps.size()+" apps");
        return tile;
    }
    private LinearLayout folderTile() {
        LinearLayout tile=Ui.column(context); tile.setGravity(Gravity.CENTER); tile.setPadding(Ui.dp(context,4),Ui.dp(context,10),Ui.dp(context,4),Ui.dp(context,6));
        LinearLayout preview=Ui.column(context); preview.setGravity(Gravity.CENTER);
        GradientDrawable plate=new GradientDrawable(); plate.setColor(0x2effffff); plate.setCornerRadius(Ui.dp(context,theme.iconRadius())); preview.setBackground(plate);
        for(int row=0;row<2;row++) {
            LinearLayout line=Ui.row(context); line.setGravity(Gravity.CENTER);
            for(int column=0;column<2;column++) {
                ImageView icon=new ImageView(context); icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                icon.setPadding(Ui.dp(context,1),Ui.dp(context,1),Ui.dp(context,1),Ui.dp(context,1));
                icon.setVisibility(View.INVISIBLE);
                line.addView(icon,new LinearLayout.LayoutParams(Ui.dp(context,27),Ui.dp(context,27)));
            }
            preview.addView(line,new LinearLayout.LayoutParams(-2,-2));
        }
        tile.addView(preview,new LinearLayout.LayoutParams(Ui.dp(context,58),Ui.dp(context,58)));
        TextView label=Ui.text(context,theme,"",12); label.setTextColor(android.graphics.Color.WHITE); label.setShadowLayer(Ui.dp(context,3),0,Ui.dp(context,1),android.graphics.Color.BLACK);
        label.setGravity(Gravity.CENTER); label.setMaxLines(2); label.setEllipsize(android.text.TextUtils.TruncateAt.END); label.setMinHeight(Ui.dp(context,36));
        tile.addView(label,new LinearLayout.LayoutParams(-1,Ui.dp(context,36)));
        return tile;
    }
}
