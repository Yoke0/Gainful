package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.GainfulDataProto
import okio.Path

const val DATASTORE_FILE = "gainful.datastore_pb"

expect fun createGainfulDataStore(produceFile: () -> Path): DataStore<GainfulDataProto>
