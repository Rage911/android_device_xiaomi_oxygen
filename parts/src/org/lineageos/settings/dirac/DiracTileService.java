package org.lineageos.settings.dirac;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class DiracTileService extends TileService {

    private DiracUtils mDiracUtils;

    @Override
    public void onStartListening() {
        mDiracUtils = DiracUtils.getInstance(this);
        refresh();
        super.onStartListening();
    }

    @Override
    public void onClick() {
        mDiracUtils.setEnabled(!mDiracUtils.isDiracEnabled());
        refresh();
        super.onClick();
    }

    private void refresh() {
        final Tile tile = getQsTile();
        tile.setState(mDiracUtils.isDiracEnabled() ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }
}
