type OneClassName = { className?: string };
type TwoClassNames = OneClassName & { className2?: string };
type ThreeClassNames = TwoClassNames & { className3?: string };

export type {
  OneClassName as FeatureCardStyles,
  OneClassName as FeatureCard2Styles,
  OneClassName as Logo2Styles,
  OneClassName as Logo4Styles,
  OneClassName as TextLinkStyles,
  TwoClassNames as TileStyles,
  ThreeClassNames as Tile2Styles,
  ThreeClassNames as Tile3Styles,
  OneClassName as Tile4Styles,
  TwoClassNames as Tile5Styles,
  TwoClassNames as Tile6Styles,
  OneClassName as Tile7Styles,
  OneClassName as Tile8Styles,
  ThreeClassNames as Tile9Styles,
  TwoClassNames as Tile10Styles,
  OneClassName as Tile13Styles,
  TwoClassNames as Tile14Styles,
  TwoClassNames as Tile15Styles,
  OneClassName as Tile16Styles,
  OneClassName as Tile17Styles,
};
