package com.snitunnel.app;

import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Real Quick Settings tile: tap connects or disconnects the selected config. */
public final class QuickTileService extends TileService {
    @Override public void onStartListening(){super.onStartListening();sync();}
    @Override public void onClick(){
        super.onClick();
        if(TunnelService.active){
            startService(new Intent(this,TunnelService.class).setAction("STOP"));
        }else{
            // The app has already obtained VPN permission before exposing the tile.
            startForegroundService(new Intent(this,TunnelService.class).setAction("CONNECT"));
        }
        sync();
    }
    private void sync(){
        Tile tile=getQsTile();
        if(tile==null)return;
        tile.setLabel("SNI Tunnel");
        tile.setState(TunnelService.active?(TunnelService.verified?Tile.STATE_ACTIVE:Tile.STATE_UNAVAILABLE):Tile.STATE_INACTIVE);
        tile.setContentDescription(TunnelService.active?"Disconnect SNI Tunnel":"Connect SNI Tunnel");
        tile.updateTile();
    }
}
