package com.moyue.reader.ui;

import javax.swing.TransferHandler;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Accepts OS file drops and forwards the dropped files to the import pipeline. */
public final class FileDropHandler extends TransferHandler {
    private final Consumer<List<File>> consumer;

    public FileDropHandler(Consumer<List<File>> consumer) {
        this.consumer = consumer;
    }

    @Override
    public boolean canImport(TransferSupport support) {
        return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
    }

    @Override
    public int getSourceActions(javax.swing.JComponent component) {
        return COPY;
    }

    @Override
    public boolean importData(TransferSupport support) {
        if (!canImport(support)) {
            return false;
        }
        try {
            Transferable transferable = support.getTransferable();
            Object data = transferable.getTransferData(DataFlavor.javaFileListFlavor);
            if (data instanceof List) {
                final List<File> files = new ArrayList<File>();
                for (Object item : (List<?>) data) {
                    if (item instanceof File) {
                        files.add((File) item);
                    }
                }
                if (!files.isEmpty()) {
                    javax.swing.SwingUtilities.invokeLater(() -> consumer.accept(files));
                    return true;
                }
            }
        } catch (Exception e) {
            com.moyue.reader.core.AppLog.warn("File drop failed: " + e.getMessage());
        }
        return false;
    }
}
