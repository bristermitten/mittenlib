package me.bristermitten.mittenlib.annotations.domain

/** How a value is written in a config file */
enum DataKind:
  case Text, Whole, Decimal, Flag, Sequence, Mapping
